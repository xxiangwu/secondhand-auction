package com.auction.vo;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;
import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@AllArgsConstructor
@NoArgsConstructor
@Builder
public class UserItemPageQueryVO implements Serializable {

    private Long id;

    private Long sellerId;
    private String sellerNickname; 
    private String title;

    /** 商品分类ID（关联 category.id） */
    private Long categoryId;

    private String categoryName;

    private String description;
    private String coverImageUrl;

    /** 1-一口价直卖，2-限时竞价拍卖 */
    private Integer saleMode;

    /** PENDING_AUDIT / ON_SALE / AUCTIONING / SOLD / UNSOLD / CLOSED / REJECTED */
    private String status;

    // 一口价字段
    private BigDecimal fixedPrice;
    private Integer stock;

    // 限时竞价字段
    private BigDecimal startPrice;
    private BigDecimal bidIncrement;
    /** 参拍保证金，不能大于起拍价（保证尾款不为负） */
    private BigDecimal depositAmount;
    /** 竞拍时长（分钟）：审核通过时 auctionEndTime = 审核通过时间 + 时长 */
    private Integer auctionDurationMinutes;
    private BigDecimal currentBidPrice;

    private Long currentBidderId;
    private Integer bidCount;
    private LocalDateTime auctionStartTime;
    private LocalDateTime auctionEndTime;
    private Integer extendCount;
    private String auditRemark;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;
}
