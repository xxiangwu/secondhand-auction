package com.auction.entity;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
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
@TableName("wallet_ledger")
public class WalletLedger implements Serializable {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long userId;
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

    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createTime;
}
