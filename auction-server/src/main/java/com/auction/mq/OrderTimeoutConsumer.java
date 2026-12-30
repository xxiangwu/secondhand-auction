package com.auction.mq;

import com.auction.constant.MqConstants;
import com.auction.entity.TradeOrder;
import com.auction.enumeration.OrderStatus;
import com.auction.mapper.TradeOrderMapper;
import com.auction.service.UserOrderService;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import lombok.extern.slf4j.Slf4j;
import org.apache.rocketmq.spring.annotation.RocketMQMessageListener;
import org.apache.rocketmq.spring.core.RocketMQListener;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

@Component
@Slf4j
@RocketMQMessageListener(topic = MqConstants.ORDER_TIMEOUT_TOPIC, consumerGroup = MqConstants.ORDER_TIMEOUT_GROUP)
public class OrderTimeoutConsumer implements RocketMQListener<String> {

    @Autowired
    private TradeOrderMapper tradeOrderMapper;

    @Autowired
    private UserOrderService userOrderService;

    /**
     * @param orderNo
     */
    @Override
    public void onMessage(String orderNo) {
        log.info("订单超时关单消息接收成功, orderNo={}", orderNo);
        TradeOrder tradeOrder = tradeOrderMapper.selectOne(new LambdaQueryWrapper<TradeOrder>().eq(TradeOrder::getOrderNo, orderNo));
        if (tradeOrder == null || !OrderStatus.PENDING_PAY.name().equals(tradeOrder.getStatus())){
            log.info("订单不存在或状态不是待支付，无需处理, orderNo={}", orderNo);
            return;
        }
        // 执行关单逻辑（复用幂等 CAS 方法）
        boolean result = userOrderService.cancelPendingOrder(tradeOrder, "超时未支付，系统自动取消");
        log.info("订单超时关单结果, result={}", result);

        }



    }

