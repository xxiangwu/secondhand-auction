package com.auction.constant;

public class MqConstants {

    /** 待支付订单超时关单 Topic */
    public static final String ORDER_TIMEOUT_TOPIC = "order-timeout-topic";
    /** 竞拍到期自动结拍 Topic */
    public static final String AUCTION_SETTLE_TOPIC = "auction-settle-topic";

    /** 订单超时消费者组 */
    public static final String ORDER_TIMEOUT_GROUP = "order-timeout-consumer";
    /** 竞拍结拍消费者组 */
    public static final String AUCTION_SETTLE_GROUP = "auction-settle-consumer";
}
