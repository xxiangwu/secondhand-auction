package com.auction.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import lombok.Data;
import lombok.ToString;

import java.io.Serializable;

@Data
public class UserDTO implements Serializable {

    @NotBlank(message = "用户名不能为空")
    private String username;

    @ToString.Exclude
    private String password;

    @NotBlank(message = "昵称不能为空")
    private String nickname;

    @NotBlank(message = "手机号不能为空")
    @Pattern(regexp = "^1[3-9]\\d{9}$", message = "请输入11位有效手机号")
    private String phone;
}
