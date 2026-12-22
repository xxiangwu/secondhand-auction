package com.auction.service.impl.user;

import com.auction.constant.MessageConstants;
import com.auction.context.UserContext;
import com.auction.dto.OrderActionDTO;
import com.auction.entity.Item;
import com.auction.entity.TradeOrder;
import com.auction.enumeration.ItemStatus;
import com.auction.enumeration.OrderStatus;
import com.auction.enumeration.ResultCode;
import com.auction.enumeration.SaleMode;
import com.auction.exception.BusinessException;
import com.auction.mapper.ItemMapper;
import com.auction.mapper.TradeOrderMapper;
import com.auction.service.UserOrderService;
import com.auction.service.UserWalletService;
import com.auction.service.strategy.TradeOrderStrategy;
import com.auction.vo.OrderCreateVO;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
public class UserOrderServiceImpl implements UserOrderService {

    @Autowired
    private ItemMapper itemMapper;

    private final Map<SaleMode, TradeOrderStrategy> strategyMap;
    public UserOrderServiceImpl(List<TradeOrderStrategy> strategies) {
        this.strategyMap = strategies.stream()
                .collect(Collectors.toMap(TradeOrderStrategy::supportedMode, Function.identity()));
    }

    @Autowired
    private TradeOrderMapper tradeOrderMapper;

    @Autowired
    private UserWalletService userWalletService;





    /**
     * 一口价下单订单生产策略路由
     * @param itemId
     * @param orderCreateDTO
     * @return
     */
    @Override
    @Transactional
    public OrderCreateVO createFixedPriceOrder(Long itemId, OrderActionDTO orderCreateDTO) {

        Item item = itemMapper.selectById(itemId);
        if (item == null) {
            throw new BusinessException(ResultCode.ITEM_NOT_FOUND);
        }
        Long buyerId = UserContext.getCurrentUserId();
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
    }

    /**
     * 支付订单
     * @param orderNo
     * @param orderCreateDTO
     */
    @Override
    @Transactional
    public void payOrder(String orderNo, OrderActionDTO orderActionDTO) {
        Long userId = UserContext.getCurrentUserId();
        LocalDateTime now = LocalDateTime.now();

        TradeOrder tradeOrder = tradeOrderMapper.selectOne(new LambdaQueryWrapper<TradeOrder>().eq(TradeOrder::getOrderNo, orderNo));
        if(tradeOrder == null){
            throw new BusinessException(ResultCode.ORDER_NOT_FOUND);
        }
        // 1. 验证订单状态
        if (!tradeOrder.getStatus().equals(OrderStatus.PENDING_PAY.name())) {
            throw new BusinessException(ResultCode.ORDER_STATUS_INVALID, MessageConstants.ORDER_STATUS_NOT_ALLOW_PAY);
        }
        // 2. 验证支付截止时间
        if (tradeOrder.getPayExpireTime().isBefore(now)) {
            throw new BusinessException(ResultCode.ORDER_EXPIRED);
        }
        // 3. 验证用户
        if (!tradeOrder.getBuyerId().equals(userId)) {
            throw new BusinessException(ResultCode.FORBIDDEN,MessageConstants.CANNOT_BUY_OWN_AUCTION);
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
        }}


        // 公共取消方法（买家主动取消 + 超时未支付定时任务 共用！）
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
            if (SaleMode.FIXED_PRICE.getCode()==(order.getSaleMode())) {
                // 一口价：恢复库存，若商品为 SOLD 则改回 ON_SALE
                itemMapper.restoreStock(order.getItemId());
            } else if (SaleMode.AUCTION.getCode()==(order.getSaleMode())) {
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
            return true;
        }

    /**
     * 卖家发货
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
                .set(TradeOrder::getStatus, OrderStatus.SHIPPED.name())
                .set(TradeOrder::getShipTime, LocalDateTime.now())
                .set(TradeOrder::getConfirmExpireTime, now.plusDays(7));
        if (orderActionDTO != null && StringUtils.hasText(orderActionDTO.getTrackingNo())) {
            updateWrapper.set(TradeOrder::getTrackingNo, orderActionDTO.getTrackingNo());
        }
        int rows = tradeOrderMapper.update(null, updateWrapper);
        if (rows == 0) {
            throw new BusinessException(ResultCode.ORDER_STATUS_INVALID);
        }


    }


}




