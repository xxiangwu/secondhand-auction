package com.auction.dto;

import lombok.Data;

import java.io.Serializable;

@Data
public class LedgerPageQueryDTO implements Serializable {

    private int page = 1;

    private int pageSize = 10;

   private String bizType;
}
