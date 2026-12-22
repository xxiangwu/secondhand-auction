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
public class UserDepositVO implements Serializable {

    private Long id;
    private String depositNo;
    private Long itemId;
    private String itemTitle;
    private BigDecimal amount;

    /** FROZEN / DEDUCTED / REFUNDED / FORFEITED */
    private String status;

    private LocalDateTime refundTime;
    private LocalDateTime createTime;
}
