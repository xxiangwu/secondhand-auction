package com.auction.dto;

import lombok.Data;

import java.io.Serializable;

@Data
public class AuditDTO implements Serializable {

    //审核是否通过
    /**true通过，false驳回**/
    private boolean approved;

    //审核备注
    private String auditRemark;
}
