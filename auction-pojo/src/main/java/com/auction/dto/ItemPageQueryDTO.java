package com.auction.dto;

import lombok.Data;

import java.io.Serializable;

@Data
public class ItemPageQueryDTO implements Serializable {

    //页码
    private int page = 1;

    //每页记录数
    private int pageSize = 10;

    private Long categoryId;

    //关键词模糊搜索
    private String keyword;

    private String status;

    private Integer saleMode;


}
