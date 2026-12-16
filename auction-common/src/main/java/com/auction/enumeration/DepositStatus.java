package com.auction.enumeration;

public enum DepositStatus {
    /** 竞拍中，已冻结 */
    FROZEN,
    /** 竞拍中标，已抵扣部分货款 */
    DEDUCTED,
    /** 竞拍落标，已退还至可用余额 */
    REFUNDED,
    /** 中标后拒付尾款，违约罚没 */
    FORFEITED
}
