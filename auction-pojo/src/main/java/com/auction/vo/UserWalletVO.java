package com.auction.vo;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;
import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class UserWalletVO implements Serializable {

    private Long userId;
    private BigDecimal availableBalance;
    private BigDecimal frozenBalance;;

    private LocalDateTime updateTime;

}
