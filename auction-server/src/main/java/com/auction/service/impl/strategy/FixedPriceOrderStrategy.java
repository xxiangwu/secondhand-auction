package com.auction.service.impl.strategy;

import com.auction.cache.CacheClient;
import com.auction.constant.MessageConstants;
import com.auction.constant.MqConstants;
import com.auction.constant.RedisConstants;
import com.auction.entity.Item;
import com.auction.entity.TradeOrder;
import com.auction.enumeration.ItemStatus;
import com.auction.enumeration.OrderStatus;
import com.auction.enumeration.ResultCode;
import com.auction.enumeration.SaleMode;
import com.auction.exception.BusinessException;
import com.auction.mapper.ItemMapper;
import com.auction.mapper.TradeOrderMapper;
import com.auction.mq.MqMessageProducer;
import com.auction.service.strategy.TradeOrderStrategy;
import com.auction.utils.RedisIDWorker;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Service
public class FixedPriceOrderStrategy implements TradeOrderStrategy {

    @Autowired
    private ItemMapper itemMapper;

    @Autowired
    private TradeOrderMapper tradeOrderMapper;

    @Autowired
    private CacheClient cacheClient;

    @Autowired
    private RedisIDWorker redisIDWorker;

    @Autowired
    private MqMessageProducer mqMessageProducer;


    /**
     * 返回当前策略支持的交易模式
     */
    @Override
    public SaleMode supportedMode() {
        //一口价交易模式
        return SaleMode.FIXED_PRICE;
    }

    /**
     * 按对应模式创建统一交易订单
     *
     * @param item    商品快照
     * @param buyerId 买家/中标人ID
     * @return 生成的统一交易订单
     */
    @Override
    @Transactional
    public TradeOrder createOrder(Item item, Long buyerId, String shippingAddress ) {
        if (SaleMode.fromCode(item.getSaleMode()) != SaleMode.FIXED_PRICE
                || !ItemStatus.ON_SALE.name().equals(item.getStatus())) {
            throw new BusinessException(ResultCode.ITEM_STATUS_INVALID);
        }
        if (item.getSellerId().equals(buyerId)) {
            throw new BusinessException(ResultCode.FORBIDDEN, MessageConstants.CANNOT_BUY_OWN_ITEM);
        }

        //判断订单是否已经存在
        //一人一单
        Long count = tradeOrderMapper.selectCount(new LambdaQueryWrapper<TradeOrder>()
                .eq(TradeOrder::getItemId, item.getId())
                .eq(TradeOrder::getBuyerId, buyerId)
                .eq(TradeOrder::getStatus, OrderStatus.PENDING_PAY.name()));
        if (count > 0) {
            throw new BusinessException(ResultCode.CONFLICT, MessageConstants.ALREADY_HAVE_PENDING_ORDER);
        }

        // 2. CAS 原子扣库存（stock > 0 防超卖，扣到 0 自动变 SOLD）
        int rows = itemMapper.deductStock(item.getId());
        if (rows == 0) {
            throw new BusinessException(ResultCode.ITEM_OUT_OF_STOCK);
        }
        cacheClient.deleteAfterCommit(RedisConstants.CACHE_ITEM_KEY + item.getId());
        // 3. 生成统一交易订单（15 分钟内有效）
        String orderNo = "ORD" + redisIDWorker.nextId("order");
        LocalDateTime now = LocalDateTime.now();
        TradeOrder order = TradeOrder.builder()
                .orderNo(orderNo)
                .itemId(item.getId())
                .sellerId(item.getSellerId())
                .buyerId(buyerId)
                .saleMode(SaleMode.FIXED_PRICE.getCode())
                .totalAmount(item.getFixedPrice())
                .depositDeducted(BigDecimal.ZERO)
                .payableAmount(item.getFixedPrice())
                .status(OrderStatus.PENDING_PAY.name())
                .shippingAddress(StringUtils.hasText(shippingAddress) ? shippingAddress : null)
                .payExpireTime(now.plusMinutes(15))
                .build();
        tradeOrderMapper.insert(order);
        mqMessageProducer.sendDelayAfterCommit(MqConstants.ORDER_TIMEOUT_TOPIC, orderNo, orderNo, order.getPayExpireTime());
        return order;


    }
}
