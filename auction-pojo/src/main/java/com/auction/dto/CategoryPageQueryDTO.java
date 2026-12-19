package com.auction.dto;

import lombok.Data;

import java.io.Serializable;

@Data
public class CategoryPageQueryDTO implements Serializable {

    //页码
    private int page = 1;

    //每页记录数
    private int pageSize = 10;

    //分类名称
    private String name;

    //分类状态
    private Integer status;
}
