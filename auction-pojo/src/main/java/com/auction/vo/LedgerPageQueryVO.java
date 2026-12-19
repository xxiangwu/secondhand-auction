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
public class LedgerPageQueryVO implements Serializable {

    private Long id;

    private String bizNo;
    private String bizType;
    /** 业务金额（始终为正数） */
    private BigDecimal amount;
    /** 本笔可用余额变动（带正负号） */
    private BigDecimal availableChange;
    /** 本笔冻结余额变动（带正负号） */
    private BigDecimal frozenChange;
    private BigDecimal availableBalanceAfter;
    private BigDecimal frozenBalanceAfter;
    private String remark;


    private LocalDateTime createTime;
}

