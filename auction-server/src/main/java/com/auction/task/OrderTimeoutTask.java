package com.auction.task;

import com.auction.entity.TradeOrder;
import com.auction.enumeration.OrderStatus;
import com.auction.mapper.TradeOrderMapper;
import com.auction.service.UserOrderService;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.List;


@Component
@Slf4j
public class OrderTimeoutTask {
    @Autowired
    private TradeOrderMapper tradeOrderMapper;
    @Autowired
    private UserOrderService userOrderService;
    /** 每5分钟扫描超时未支付、超时未发货、超时自动确认收货的订单 */
    @Scheduled(cron = "0 */5 * * * *")
    public void processTimeoutOrders() {
        LocalDateTime now = LocalDateTime.now();
        // 1. 待支付超时（命中 idx_status_pay_expire）
        List<TradeOrder> unpaidOrders = tradeOrderMapper.selectList(
                new LambdaQueryWrapper<TradeOrder>()
                        .eq(TradeOrder::getStatus, OrderStatus.PENDING_PAY.name())
                        .le(TradeOrder::getPayExpireTime, now));
        for (TradeOrder order : unpaidOrders) {
            try {
                userOrderService.cancelPendingOrder(order, "超时未支付，系统自动取消");
            } catch (Exception e) {
                log.error("待支付超时关单异常, orderNo={}", order.getOrderNo(), e);
            }
        }
        // 2. 卖家 72h 超时未发货（命中 idx_status_ship_expire）
        List<TradeOrder> unshippedOrders = tradeOrderMapper.selectList(
                new LambdaQueryWrapper<TradeOrder>()
                        .eq(TradeOrder::getStatus, OrderStatus.PAID.name())
                        .le(TradeOrder::getShipExpireTime, now));
        for (TradeOrder order : unshippedOrders) {
            try {
                userOrderService.cancelUnshippedOrder(order);
            } catch (Exception e) {
                log.error("发货超时自动退款异常, orderNo={}", order.getOrderNo(), e);
            }
        }
        // 3. 发货满 7 天自动确认收货（命中 idx_status_confirm_expire）
        List<TradeOrder> unconfirmedOrders = tradeOrderMapper.selectList(
                new LambdaQueryWrapper<TradeOrder>()
                        .eq(TradeOrder::getStatus, OrderStatus.SHIPPED.name())
                        .le(TradeOrder::getConfirmExpireTime, now));
        for (TradeOrder order : unconfirmedOrders) {
            try {
                userOrderService.completeShippedOrder(order);
            } catch (Exception e) {
                log.error("自动确认收货异常, orderNo={}", order.getOrderNo(), e);
            }
        }
    }
}
