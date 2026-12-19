package com.auction.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;
import lombok.ToString;

import java.io.Serializable;


@Data
public class UserPasswordDTO implements Serializable {

    @ToString.Exclude
    @NotBlank
    private String oldPassword;

    @ToString.Exclude
    @NotBlank
    private String newPassword;
}
