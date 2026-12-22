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
public class OrderCreateVO implements Serializable {

    private String orderNo;
    private Long itemId;
    private BigDecimal totalAmount;
    private BigDecimal payableAmount;
    private String status;
    private LocalDateTime payExpireTime;
}
