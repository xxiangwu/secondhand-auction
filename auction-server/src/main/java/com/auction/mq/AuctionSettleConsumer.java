package com.auction.mq;

import com.auction.constant.MqConstants;
import com.auction.entity.Item;
import com.auction.enumeration.ItemStatus;
import com.auction.mapper.ItemMapper;
import com.auction.service.UserOrderService;
import lombok.extern.slf4j.Slf4j;
import org.apache.rocketmq.spring.annotation.RocketMQMessageListener;
import org.apache.rocketmq.spring.core.RocketMQListener;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;

@Component
@Slf4j
@RocketMQMessageListener(topic = MqConstants.AUCTION_SETTLE_TOPIC, consumerGroup = MqConstants.AUCTION_SETTLE_GROUP)
public class AuctionSettleConsumer implements RocketMQListener<String> {

    @Autowired
    private ItemMapper itemMapper;
    @Autowired
    private UserOrderService userOrderService;

    /**
     * @param message
     */
    @Override
    public void onMessage(String message) {
        log.info("拍卖结算消息接收成功, message={}", message);
        Long itemId = Long.valueOf(message);
        Item item = itemMapper.selectById(itemId);
        if (item == null || !ItemStatus.AUCTIONING.name().equals(item.getStatus())){
            log.info("商品不存在或商品状态不是拍卖中, itemId={}", itemId);
            return;
        }
        if (item.getAuctionEndTime() != null && LocalDateTime.now().isBefore(item.getAuctionEndTime())){
            log.info("商品未结束拍卖, itemId={}", itemId);
            return;
        }
        userOrderService.settleAuctionItem(itemId);
        
    }
}
