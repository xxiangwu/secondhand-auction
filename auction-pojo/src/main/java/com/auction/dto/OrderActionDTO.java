package com.auction.dto;

import lombok.Data;

import java.io.Serializable;


@Data
public class OrderActionDTO implements Serializable {

    private String shippingAddress;
    private String cancelReason;
    private String trackingNo;


}
