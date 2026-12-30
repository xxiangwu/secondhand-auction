package com.auction.service.impl.strategy;

import com.auction.constant.MqConstants;
import com.auction.entity.Item;
import com.auction.entity.TradeOrder;
import com.auction.enumeration.OrderStatus;
import com.auction.enumeration.ResultCode;
import com.auction.enumeration.SaleMode;
import com.auction.exception.BusinessException;
import com.auction.mapper.TradeOrderMapper;
import com.auction.mq.MqMessageProducer;
import com.auction.service.strategy.TradeOrderStrategy;
import com.auction.utils.RedisIDWorker;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Service
public class AuctionSettleOrderStrategy implements TradeOrderStrategy {

    @Autowired
    private TradeOrderMapper tradeOrderMapper;
    @Autowired
    private RedisIDWorker redisIDWorker;

    @Autowired
    private MqMessageProducer mqMessageProducer;

    @Override
    public SaleMode supportedMode() {
        return SaleMode.AUCTION;
    }
    @Override
    public TradeOrder createOrder(Item item, Long buyerId, String shippingAddress) {
        if (SaleMode.fromCode(item.getSaleMode()) != SaleMode.AUCTION
                || buyerId == null
                || item.getCurrentBidPrice() == null) {
            throw new BusinessException(ResultCode.ITEM_STATUS_INVALID, "竞拍商品状态异常，无法结拍转单");
        }
        BigDecimal totalAmount = item.getCurrentBidPrice();
        BigDecimal depositDeducted = item.getDepositAmount();
        BigDecimal payableAmount = totalAmount.subtract(depositDeducted);
        if (payableAmount.compareTo(BigDecimal.ZERO) < 0) {
            payableAmount = BigDecimal.ZERO;
        }
        String orderNo = "ORD" + redisIDWorker.nextId("order");
        LocalDateTime now = LocalDateTime.now();
        TradeOrder order = TradeOrder.builder()
                .orderNo(orderNo)
                .itemId(item.getId())
                .sellerId(item.getSellerId())
                .buyerId(buyerId)
                .saleMode(SaleMode.AUCTION.getCode())
                .totalAmount(totalAmount)
                .depositDeducted(depositDeducted)
                .payableAmount(payableAmount)
                .status(OrderStatus.PENDING_PAY.name())
                .payExpireTime(now.plusHours(24))   // 竞拍中标单 24 小时内付尾款
                .build();
        tradeOrderMapper.insert(order);
        mqMessageProducer.sendDelayAfterCommit(MqConstants.ORDER_TIMEOUT_TOPIC, orderNo, orderNo, order.getPayExpireTime());
        return order;
    }
}
