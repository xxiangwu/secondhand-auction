package com.auction.enumeration;

public enum ItemStatus {
    /** 待审核 */
    PENDING_AUDIT,
    /** 一口价在售 */
    ON_SALE,
    /** 限时竞价进行中 */
    AUCTIONING,
    /** 已售出 / 已成交 */
    SOLD,
    /** 竞拍流拍 */
    UNSOLD,
    /** 卖家主动下架或管理员强制关闭 */
    CLOSED,
    /** 审核驳回 */
    REJECTED
}
