package com.auction.vo;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;
import java.time.LocalDateTime;

@Data
@AllArgsConstructor
@NoArgsConstructor
@Builder
public class UserPageQueryVO implements Serializable {

    private Long id;

    private String username;

    private String nickname;

    private String phone;

    private String role;

    private Integer status;

    private LocalDateTime createTime;
}
