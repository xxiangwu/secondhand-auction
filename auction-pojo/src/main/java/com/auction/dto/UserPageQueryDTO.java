package com.auction.dto;

import lombok.Data;

import java.io.Serializable;

@Data
public class UserPageQueryDTO implements Serializable {

    private int page = 1;

    private int pageSize = 10;

    private String username;

    //账号身份
    private String role;

    //账号状态
    private Integer status;
}
