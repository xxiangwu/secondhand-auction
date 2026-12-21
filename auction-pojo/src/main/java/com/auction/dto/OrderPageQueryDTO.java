package com.auction.dto;

import lombok.Data;
import org.springframework.format.annotation.DateTimeFormat;

import java.io.Serializable;
import java.time.LocalDateTime;

@Data
public class OrderPageQueryDTO implements Serializable {

    //页码
    private int page = 1;

    //每页记录数
    private int pageSize = 10;

    //订单号
    private String orderNo;

    //订单状态
    private String status;

    //销售模式
    private Integer saleMode;

    @DateTimeFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime beginTime;

    @DateTimeFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime endTime;
}

