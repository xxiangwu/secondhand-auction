package com.auction.enumeration;

public enum OrderStatus {
    /** 待支付（下单后15分钟内有效） */
    PENDING_PAY,
    /** 已支付，待卖家发货 */
    PAID,
    /** 已发货，待买家确认收货 */
    SHIPPED,
    /** 确认收货，已结算完成 */
    COMPLETED,
    /** 已取消（主动取消或超时自动关单） */
    CANCELLED
}
