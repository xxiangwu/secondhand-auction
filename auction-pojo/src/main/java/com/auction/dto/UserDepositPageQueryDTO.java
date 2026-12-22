package com.auction.dto;

import lombok.Data;

import java.io.Serializable;

@Data
public class UserDepositPageQueryDTO implements Serializable {

    private Integer page = 1;
    private Integer pageSize = 10;
    private String status;
}
