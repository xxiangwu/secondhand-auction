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
public class UserProfileVO implements Serializable {

    private Long id;
    private String username;
    private String nickname;
    private String role;
    private String phone;
    private String avatarUrl;
    private LocalDateTime createTime;

}
