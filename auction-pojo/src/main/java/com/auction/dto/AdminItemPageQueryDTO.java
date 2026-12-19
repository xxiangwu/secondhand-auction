package com.auction.dto;


import lombok.Data;

import java.io.Serializable;

@Data
public class AdminItemPageQueryDTO implements Serializable {

    private int page = 1;

    private int pageSize = 10;

    private Long categoryId;

    //关键词模糊搜索
    private String keyword;

    private String status;

    private Integer saleMode;

    private Long sellerId;




}
