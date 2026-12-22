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
public class BidPageQueryVO implements Serializable {
    private Long id;

    private Long itemId;

    private String bidderNickname;

    private BigDecimal bidAmount;

    /** 是否触发结拍前60秒延时：0-否，1-是 */
    private Integer triggeredExtension;

    private LocalDateTime createTime;
}
