package com.auction.vo;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;
import java.math.BigDecimal;

@Data
@AllArgsConstructor
@NoArgsConstructor
@Builder
public class AuctionDepositVO implements Serializable {
    private String depositNo;
    private Long itemId;
    private BigDecimal amount;

    /** FROZEN / DEDUCTED / REFUNDED / FORFEITED */
    private String status;
}
