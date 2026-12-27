package com.auction.service.impl.user;

import com.auction.cache.CacheClient;
import com.auction.constant.MessageConstants;
import com.auction.constant.RedisConstants;
import com.auction.context.UserContext;
import com.auction.dto.OrderActionDTO;
import com.auction.dto.UserOrderPageQueryDTO;
import com.auction.entity.Item;
import com.auction.entity.TradeOrder;
import com.auction.enumeration.ItemStatus;
import com.auction.enumeration.OrderStatus;
import com.auction.enumeration.ResultCode;
import com.auction.enumeration.SaleMode;
import com.auction.exception.BusinessException;
import com.auction.mapper.ItemMapper;
import com.auction.mapper.TradeOrderMapper;
import com.auction.result.PageResult;
import com.auction.service.UserOrderService;
import com.auction.service.UserWalletService;
import com.auction.service.strategy.TradeOrderStrategy;
import com.auction.vo.OrderCreateVO;
import com.auction.vo.OrderVO;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
public class UserOrderServiceImpl implements UserOrderService {

    @Autowired
    private ItemMapper itemMapper;

    @Autowired
    private CacheClient cacheClient;

    private final Map<SaleMode, TradeOrderStrategy> strategyMap;

    public UserOrderServiceImpl(List<TradeOrderStrategy> strategies) {
        this.strategyMap = strategies.stream()
                .collect(Collectors.toMap(TradeOrderStrategy::supportedMode, Function.identity()));
    }

    @Autowired
    private TradeOrderMapper tradeOrderMapper;

    @Autowired
    private UserWalletService userWalletService;

    @Autowired
    private RedissonClient redissonClient;


    /**
     * 一口价下单订单生产策略路由
     *
     * @param itemId
     * @param orderCreateDTO
     * @return
     */
    @Override
    public OrderCreateVO createFixedPriceOrder(Long itemId, OrderActionDTO orderCreateDTO) {
        Long buyerId = UserContext.getCurrentUserId();
        // 用 Redisson 分布式锁按 itemId:buyerId 加锁防「一人一单」重复下单；防超卖由 deductStock 原子 CAS 兜底
        RLock lock = redissonClient.getLock(RedisConstants.LOCK_ITEM_BUY_KEY + itemId + ":" + buyerId);
        //获取锁对象
        boolean isLock;
        try {
            isLock = lock.tryLock(3, TimeUnit.SECONDS);
        }catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new BusinessException(ResultCode.CONFLICT, "系统繁忙，请重试");
        }
        if (!isLock){
            throw new BusinessException(ResultCode.CONFLICT);
        }
        try{
            Item item = itemMapper.selectById(itemId);
            if (item == null) {
                throw new BusinessException(ResultCode.ITEM_NOT_FOUND);
            }
            String shippingAddress = orderCreateDTO == null ? null : orderCreateDTO.getShippingAddress();
            // 按模式路由到 FixedPriceOrderStrategy
            TradeOrderStrategy strategy = strategyMap.get(SaleMode.FIXED_PRICE);
            TradeOrder order = strategy.createOrder(item, buyerId, shippingAddress);
            return OrderCreateVO.builder()
                    .orderNo(order.getOrderNo())
                    .itemId(order.getItemId())
                    .totalAmount(order.getTotalAmount())
                    .payableAmount(order.getPayableAmount())
                    .status(order.getStatus())
                    .payExpireTime(order.getPayExpireTime())
                    .build();
        }finally {
            if (lock.isHeldByCurrentThread()) {
                lock.unlock();
            }
        }
    }

    /**
     * 支付订单
     *
     * @param orderNo
     * @param orderCreateDTO
     */
    @Override
    @Transactional
    public void payOrder(String orderNo, OrderActionDTO orderActionDTO) {
        Long userId = UserContext.getCurrentUserId();
        LocalDateTime now = LocalDateTime.now();

        TradeOrder tradeOrder = tradeOrderMapper.selectOne(new LambdaQueryWrapper<TradeOrder>().eq(TradeOrder::getOrderNo, orderNo));
        if (tradeOrder == null) {
            throw new BusinessException(ResultCode.ORDER_NOT_FOUND);
        }
        // 1. 验证订单状态
        if (!tradeOrder.getStatus().equals(OrderStatus.PENDING_PAY.name())) {
            throw new BusinessException(ResultCode.ORDER_STATUS_INVALID, MessageConstants.ORDER_STATUS_NOT_ALLOW_PAY);
        }
        // 2. 验证支付截止时间
        if (!now.isBefore(tradeOrder.getPayExpireTime())) {
            throw new BusinessException(ResultCode.ORDER_EXPIRED);
        }
        // 3. 验证用户
        if (!tradeOrder.getBuyerId().equals(userId)) {
            throw new BusinessException(ResultCode.FORBIDDEN);
        }

        // 2. CAS 把订单从 PENDING_PAY 改为 PAID（防并发双击、防与超时关单撞车）
        LambdaUpdateWrapper<TradeOrder> updateWrapper = new LambdaUpdateWrapper<TradeOrder>()
                .eq(TradeOrder::getOrderNo, orderNo)
                .eq(TradeOrder::getStatus, OrderStatus.PENDING_PAY.name())
                .gt(TradeOrder::getPayExpireTime, now)
                .set(TradeOrder::getStatus, OrderStatus.PAID.name())
                .set(TradeOrder::getPayTime, now)
                .set(TradeOrder::getShipExpireTime, now.plusHours(72));
        if (orderActionDTO != null && StringUtils.hasText(orderActionDTO.getShippingAddress())) {
            updateWrapper.set(TradeOrder::getShippingAddress, orderActionDTO.getShippingAddress());
        }
        int rows = tradeOrderMapper.update(null, updateWrapper);
        if (rows == 0) {
            throw new BusinessException(ResultCode.ORDER_STATUS_INVALID);
        }
        // 3. 扣款 + 写流水（如果余额不足会抛异常，整个事务自动回滚）
        userWalletService.payOrder(userId, tradeOrder.getItemId(), orderNo,
                tradeOrder.getDepositDeducted(), tradeOrder.getPayableAmount());

    }

    /**
     * 取消订单
     *
     * @param orderNo
     * @param orderActionDTO
     */
    @Override
    @Transactional
    public void cancelOrder(String orderNo, OrderActionDTO orderActionDTO) {

        Long userId = UserContext.getCurrentUserId();
        TradeOrder order = tradeOrderMapper.selectOne(
                new LambdaQueryWrapper<TradeOrder>().eq(TradeOrder::getOrderNo, orderNo));
        if (order == null) {
            throw new BusinessException(ResultCode.ORDER_NOT_FOUND);
        }
        if (!order.getBuyerId().equals(userId)) {
            throw new BusinessException(ResultCode.FORBIDDEN);
        }
        if (!OrderStatus.PENDING_PAY.name().equals(order.getStatus())) {
            throw new BusinessException(ResultCode.ORDER_STATUS_INVALID);
        }
        String reason = (orderActionDTO != null && StringUtils.hasText(orderActionDTO.getCancelReason()))
                ? orderActionDTO.getCancelReason() : "买家主动取消";
        if (!cancelPendingOrder(order, reason)) {
            throw new BusinessException(ResultCode.ORDER_STATUS_INVALID);
        }
    }

    // 公共取消方法（买家主动取消 + 超时未支付定时任务 共用）
    @Override
    @Transactional(rollbackFor = Exception.class)
    public boolean cancelPendingOrder(TradeOrder order, String reason) {
        // 1. CAS 把订单从 PENDING_PAY 改为 CANCELLED
        int rows = tradeOrderMapper.update(null, new LambdaUpdateWrapper<TradeOrder>()
                .eq(TradeOrder::getOrderNo, order.getOrderNo())
                .eq(TradeOrder::getStatus, OrderStatus.PENDING_PAY.name())
                .set(TradeOrder::getStatus, OrderStatus.CANCELLED.name())
                .set(TradeOrder::getCancelTime, LocalDateTime.now())
                .set(TradeOrder::getCancelReason, reason));
        if (rows == 0) {
            return false; // 已被支付或已被取消，直接退出
        }
        // 2. 按交易模式分别回退商品和保证金
        if (SaleMode.fromCode(order.getSaleMode()) == SaleMode.FIXED_PRICE) {
            // 一口价：恢复库存，若商品为 SOLD 则改回 ON_SALE
            itemMapper.restoreStock(order.getItemId());
        } else if (SaleMode.fromCode(order.getSaleMode()) == SaleMode.AUCTION) {
            // 竞拍中标单违约：商品 SOLD -> UNSOLD，保证金罚没赔付卖家
            itemMapper.update(null, new LambdaUpdateWrapper<Item>()
                    .eq(Item::getId, order.getItemId())
                    .eq(Item::getStatus, ItemStatus.SOLD.name())
                    .set(Item::getStatus, ItemStatus.UNSOLD.name()));
            userWalletService.forfeitDepositToSeller(
                    order.getBuyerId(),
                    order.getSellerId(),
                    order.getItemId(),
                    order.getOrderNo(),
                    order.getDepositDeducted()
            );
        }
        cacheClient.deleteAfterCommit(RedisConstants.CACHE_ITEM_KEY + order.getItemId());
        return true;
    }


    /**
     * 卖家发货
     *
     * @param orderNo
     * @param orderActionDTO
     */
    @Override
    public void shipOrder(String orderNo, OrderActionDTO orderActionDTO) {

        Long userId = UserContext.getCurrentUserId();
        LocalDateTime now = LocalDateTime.now();
        TradeOrder order = tradeOrderMapper.selectOne(
                new LambdaQueryWrapper<TradeOrder>().eq(TradeOrder::getOrderNo, orderNo));
        if (order == null) {
            throw new BusinessException(ResultCode.ORDER_NOT_FOUND);
        }
        if (!order.getSellerId().equals(userId)) {
            throw new BusinessException(ResultCode.FORBIDDEN);
        }
        if (!OrderStatus.PAID.name().equals(order.getStatus())) {
            throw new BusinessException(ResultCode.ORDER_STATUS_INVALID);
        }
        if (order.getShipExpireTime() != null && !now.isBefore(order.getShipExpireTime())) {
            throw new BusinessException(ResultCode.ORDER_STATUS_INVALID, "已超过72小时发货时限，无法发货");
        }

        // 1. CAS 把订单从 PAID 改为 SHIPPED
        LambdaUpdateWrapper<TradeOrder> updateWrapper = new LambdaUpdateWrapper<TradeOrder>()
                .eq(TradeOrder::getOrderNo, order.getOrderNo())
                .eq(TradeOrder::getStatus, OrderStatus.PAID.name())
                .gt(TradeOrder::getShipExpireTime, now)
                .set(TradeOrder::getStatus, OrderStatus.SHIPPED.name())
                .set(TradeOrder::getShipTime, now)
                .set(TradeOrder::getConfirmExpireTime, now.plusDays(7));
        if (orderActionDTO != null && StringUtils.hasText(orderActionDTO.getTrackingNo())) {
            updateWrapper.set(TradeOrder::getTrackingNo, orderActionDTO.getTrackingNo());
        }
        int rows = tradeOrderMapper.update(null, updateWrapper);
        if (rows == 0) {
            throw new BusinessException(ResultCode.ORDER_STATUS_INVALID);
        }


    }

    /**
     * 买家确认收货
     *
     * @param orderNo
     */
    @Override
    @Transactional
    public void confirmOrder(String orderNo) {
        Long userId = UserContext.getCurrentUserId();
        LocalDateTime now = LocalDateTime.now();
        TradeOrder order = tradeOrderMapper.selectOne(
                new LambdaQueryWrapper<TradeOrder>().eq(TradeOrder::getOrderNo, orderNo));
        if (order == null) {
            throw new BusinessException(ResultCode.ORDER_NOT_FOUND);
        }
        if (!order.getBuyerId().equals(userId)) {
            throw new BusinessException(ResultCode.FORBIDDEN);
        }
        if (!OrderStatus.SHIPPED.name().equals(order.getStatus())) {
            throw new BusinessException(ResultCode.ORDER_STATUS_INVALID);
        }
        if (!completeShippedOrder(order)) {
            throw new BusinessException(ResultCode.ORDER_STATUS_INVALID);
        }

    }

    //公共确认收货方法(买家主动确认收货，7 天自动确认定时任务共用)
    @Override
    @Transactional(rollbackFor = Exception.class)
    public boolean completeShippedOrder(TradeOrder order) {
        // 1. CAS 将订单从 SHIPPED 改为 COMPLETED（防重复打款）
        int rows = tradeOrderMapper.update(null, new LambdaUpdateWrapper<TradeOrder>()
                .eq(TradeOrder::getOrderNo, order.getOrderNo())
                .eq(TradeOrder::getStatus, OrderStatus.SHIPPED.name())
                .set(TradeOrder::getStatus, OrderStatus.COMPLETED.name())
                .set(TradeOrder::getCompleteTime, LocalDateTime.now()));
        if (rows == 0) {
            return false; // 已被确认收货，直接跳过
        }
        // 2. 同事务向卖家结算成交总额 totalAmount
        userWalletService.settleSeller(
                order.getSellerId(),
                order.getOrderNo(),
                order.getTotalAmount(),
                "订单确认收货，货款结算入账");
        return true;
    }


    // 公共方法：卖家超时未发货自动取消并全额退款（给 OrderTimeoutTask 定时任务调用）
    @Override
    @Transactional(rollbackFor = Exception.class)
    public boolean cancelUnshippedOrder(TradeOrder order) {
        // 1. CAS 将订单从 PAID 改为 CANCELLED（防和卖家刚好点发货撞车）
        int rows = tradeOrderMapper.update(null, new LambdaUpdateWrapper<TradeOrder>()
                .eq(TradeOrder::getOrderNo, order.getOrderNo())
                .eq(TradeOrder::getStatus, OrderStatus.PAID.name())
                .set(TradeOrder::getStatus, OrderStatus.CANCELLED.name())
                .set(TradeOrder::getCancelTime, LocalDateTime.now())
                .set(TradeOrder::getCancelReason, "卖家超时未发货，系统自动取消并全额退款"));
        if (rows == 0) {
            return false; // 卖家刚好已经发货了，跳过
        }
        // 2. 违规商品下架为 CLOSED
        itemMapper.update(null, new LambdaUpdateWrapper<Item>()
                .eq(Item::getId, order.getItemId())
                .set(Item::getStatus, ItemStatus.CLOSED.name()));
        // 3. 把 totalAmount 全额退回买家可用余额（竞拍单顺带把保证金改为 REFUNDED）
        userWalletService.refundItemTotalAmount(
                order.getBuyerId(),
                order.getItemId(),
                order.getOrderNo(),
                order.getSaleMode(),
                order.getTotalAmount(),
                "卖家超时未发货全额退款"
        );
        cacheClient.deleteAfterCommit(RedisConstants.CACHE_ITEM_KEY + order.getItemId());
        return true;
    }

    /**
     * @param itemId
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public void settleAuctionItem(Long itemId) {
        LocalDateTime now = LocalDateTime.now();
        // 1. 悲观锁锁住商品行（与出价 bid / 交保证金 payDeposit / 强下架 forceClose 彻底互斥！）
        Item item = itemMapper.selectOne(
                new LambdaQueryWrapper<Item>()
                        .eq(Item::getId, itemId)
                        .last("FOR UPDATE"));
        // 二次校验：如果等锁期间刚好有人在最后 60 秒出价触发了延时，或已被下架，直接跳过！
        if (item == null
                || SaleMode.fromCode(item.getSaleMode()) != SaleMode.AUCTION
                || !ItemStatus.AUCTIONING.name().equals(item.getStatus())
                || item.getAuctionEndTime() == null
                || now.isBefore(item.getAuctionEndTime())) {
            return;
        }

        Long winnerId = item.getCurrentBidderId();
        if (winnerId != null) {
            // 2A. 有人出价：商品改为 SOLD -> 策略模式生成中标单 -> 退还落标者保证金（跳过 winnerId）
            itemMapper.update(null, new LambdaUpdateWrapper<Item>()
                    .eq(Item::getId, itemId)
                    .set(Item::getStatus, ItemStatus.SOLD.name()));
            TradeOrderStrategy strategy = strategyMap.get(SaleMode.AUCTION);
            strategy.createOrder(item, winnerId, null);
        } else {
            // 2B. 无人出价：流拍 UNSOLD -> 退还所有已交保证金（excludeUserId 传 null）
            itemMapper.update(null, new LambdaUpdateWrapper<Item>()
                    .eq(Item::getId, itemId)
                    .set(Item::getStatus, ItemStatus.UNSOLD.name()));
        }
        String refundRemark = (winnerId != null) ? "竞拍落标退还保证金" : "竞拍流拍退还保证金";
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                userWalletService.refundItemDepositsAsync(itemId, winnerId, refundRemark);
            }
        });
        cacheClient.deleteAfterCommit(RedisConstants.CACHE_ITEM_KEY + itemId);

    }

    /**
     *用户分页查询订单
     * @param userOrderPageQueryDTO
     * @return
     */
    @Override
    public PageResult<OrderVO> pageOrder(UserOrderPageQueryDTO userOrderPageQueryDTO) {
        Page<OrderVO> page = new Page<>(userOrderPageQueryDTO.getPage(), userOrderPageQueryDTO.getPageSize());
        String roleType = userOrderPageQueryDTO.getRoleType();
        if (!"BUYER".equals(roleType) && !"SELLER".equals(roleType)) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "视角类型只能为 BUYER 或 SELLER");
        }
        tradeOrderMapper.userPage(page, UserContext.getCurrentUserId(), userOrderPageQueryDTO);
        return new PageResult<>(page.getTotal(), page.getRecords());

    }

    /**
     * 用户查询订单详情
     * @param orderNo
     * @return
     */
    @Override
    public OrderVO getByOrderNo(String orderNo) {

        OrderVO orderVO = tradeOrderMapper.getByOrderNo(orderNo);
        if (orderVO == null) {
            throw new BusinessException(ResultCode.ORDER_NOT_FOUND);
        }
        Long userId = UserContext.getCurrentUserId();
        if (!orderVO.getBuyerId().equals(userId) && !orderVO.getSellerId().equals(userId)) {
            throw new BusinessException(ResultCode.FORBIDDEN);
        }
        return orderVO;
    }


}







