package com.auction.dto;

import lombok.Data;

import java.io.Serializable;
import java.math.BigDecimal;

@Data
public class RechargeDTO implements Serializable {

    //充值金额
    private BigDecimal amount;

    //充值备注
    private String remark;
}
