package com.auction.dto;

import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.io.Serializable;

@Data
public class AuditDTO implements Serializable {

    //审核是否通过
    /**true通过，false驳回**/
    @NotNull(message = "审核结果不能为空")
    private Boolean approved;

    //审核备注
    private String auditRemark;
}
