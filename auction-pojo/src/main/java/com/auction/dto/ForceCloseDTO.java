package com.auction.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

import java.io.Serializable;

@Data
public class ForceCloseDTO implements Serializable {
    //下架原因
    @NotBlank(message = "强制下架理由不能为空")
    private String reason;
}
