package com.auction.vo;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;
import java.time.LocalDateTime;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AdminUserDetailsVO implements Serializable {

    private Long id;

    private String username;
    private String nickname;
    private String phone;
    private String avatarUrl;

    /** 角色：USER（普通用户，买/卖合一） / ADMIN（平台管理员） */
    private String role;

    /** 状态：1-正常，0-禁用（账号不做删除，封禁/注销都用禁用表示，避免与用户名、手机号唯一索引冲突） */
    private Integer status;

    private LocalDateTime createTime;
}
