package com.auction.mq;

import lombok.extern.slf4j.Slf4j;
import org.apache.rocketmq.spring.core.RocketMQTemplate;
import org.apache.rocketmq.spring.support.RocketMQHeaders;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.messaging.Message;
import org.springframework.messaging.support.MessageBuilder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.time.LocalDateTime;
import java.time.ZoneId;

@Component
@Slf4j
public class MqMessageProducer {

    @Autowired
    private RocketMQTemplate rocketMQTemplate;

    /**
     * 发送任意时间精度的延迟消息（若当前在事务中，则等事务提交后再发）
     *
     * @param topic       目标 Topic
     * @param key         业务键（如 orderNo / itemId），方便在 Dashboard 按 Key 搜索追踪
     * @param payload     消息体（纯字符串）
     * @param deliverTime 期望投递时间
     */
    public void sendDelayAfterCommit(String topic, String key, String payload, LocalDateTime deliverTime) {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    doSendDelay(topic, key, payload, deliverTime);
                }
            });
        } else {
            doSendDelay(topic, key, payload, deliverTime);
        }
    }


    private void doSendDelay(String topic, String key, String payload, LocalDateTime deliverTime) {
        try {
            long deliverTimeMills = deliverTime.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli();
            Message<String> message = MessageBuilder.withPayload(payload)
                    .setHeader(RocketMQHeaders.KEYS, key)
                    .build();
            rocketMQTemplate.syncSendDeliverTimeMills(topic, message, deliverTimeMills);
            log.info("发送延迟消息成功, topic={}, key={}, deliverTime={}", topic, key, deliverTime);
        } catch (Exception e) {
            // 发消息失败只记录日志不抛异常，避免影响主流程，后续由定时任务兜底
            log.error("发送延迟消息失败（等待定时任务兜底）, topic={}, key={}, deliverTime={}",
                    topic, key, deliverTime, e);
        }
    }

    }



