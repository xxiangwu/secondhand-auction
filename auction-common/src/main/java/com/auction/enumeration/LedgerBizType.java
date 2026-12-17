package com.auction.enumeration;

/**
 * 资金流水类型。每种类型对可用余额、冻结余额的影响见 DESIGN.md「资金流水记账规则」。
 */
public enum LedgerBizType {
    /** 模拟钱包充值：可用 + */
    RECHARGE,
    /** 参拍冻结保证金：可用 -，冻结 + */
    FREEZE_DEPOSIT,
    /** 落标、流拍或商品下架，退还保证金：冻结 -，可用 + */
    UNFREEZE_REFUND,
    /** 中标者付尾款时，冻结的保证金抵扣货款：冻结 - */
    DEDUCT_DEPOSIT,
    /** 支付订单货款/尾款：可用 - */
    PAY_ORDER,
    /** 确认收货后向卖家结算成交总额：卖家可用 + */
    SETTLE_SELLER,
    /** 卖家超时未发货，订单全额退款给买家：可用 + */
    ORDER_REFUND,
    /** 中标者超时未付尾款或主动取消订单，罚没保证金：冻结 - */
    FORFEIT_DEPOSIT,
    /** 罚没的保证金赔付给卖家：卖家可用 + */
    COMPENSATE_SELLER
}
