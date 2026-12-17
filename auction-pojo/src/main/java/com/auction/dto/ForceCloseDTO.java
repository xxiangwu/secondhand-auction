package com.auction.dto;

import lombok.Data;

import java.io.Serializable;

@Data
public class ForceCloseDTO implements Serializable {
    //下架原因
    private String reason;
}
