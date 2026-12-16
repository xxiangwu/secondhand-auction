package com.auction.enumeration;

public enum LedgerBizType {
    /** 模拟钱包充值 */
    RECHARGE,
    /** 参拍冻结保证金 */
    FREEZE_DEPOSIT,
    /** 落标退还解冻保证金 */
    UNFREEZE_REFUND,
    /** 中标保证金抵扣订单金额 */
    DEDUCT_DEPOSIT,
    /** 支付订单货款/尾款 */
    PAY_ORDER,
    /** 确认收货后向卖家打款结算 */
    SETTLE_SELLER,
    /** 订单取消退款 */
    ORDER_REFUND
}
