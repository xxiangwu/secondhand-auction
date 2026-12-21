package com.auction.dto;


import lombok.Data;

import java.io.Serializable;

@Data
public class OperationLogPageQueryDTO implements Serializable {

    private int page = 1;

    private int pageSize = 10;


    private String module;

    private Long operatorId;

    /*执行结果，1-成功，0-失败*/
    private Integer success;




}
