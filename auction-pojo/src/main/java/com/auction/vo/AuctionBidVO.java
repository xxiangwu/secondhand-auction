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
public class AuctionBidVO implements Serializable {
    private Long bidId;

    private Long itemId;

    private Integer bidCount;

    private BigDecimal currentBidPrice;

    /** 是否触发结拍前60秒延时：0-否，1-是 */
    private Integer triggeredExtension;

    private LocalDateTime auctionEndTime;
}
