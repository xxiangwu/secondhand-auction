package com.auction.enumeration;

/**
 * 竞拍保证金状态，流转见 DESIGN.md「竞拍保证金生命周期」。
 */
public enum DepositStatus {
    /** 已冻结：竞拍进行中，或已中标、等待付尾款 */
    FROZEN,
    /** 已抵扣：中标并付清尾款，保证金从冻结余额扣除、抵扣货款 */
    DEDUCTED,
    /** 已退还：落标、流拍、商品被下架，或订单因卖家超时未发货全额退款 */
    REFUNDED,
    /** 已罚没：中标后超时未付尾款或主动取消订单，保证金赔付给卖家 */
    FORFEITED
}
