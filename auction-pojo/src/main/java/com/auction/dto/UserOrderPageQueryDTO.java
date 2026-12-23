package com.auction.dto;

import lombok.Data;

import java.io.Serializable;

@Data
public class UserOrderPageQueryDTO implements Serializable {

    //页码
    private int page = 1;

    //每页记录数
    private int pageSize = 10;


    //视角类型
    private String roleType;



    //订单状态
    private String status;

    //销售模式
    private Integer saleMode;


}

