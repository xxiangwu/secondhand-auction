package com.auction.properties;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

@Data
@Component
@ConfigurationProperties(prefix = "auction.jwt")
public class JwtProperties {

    /** HS256 签名密钥，长度至少 32 字节 */
    private String secret;

    /** 过期时间（秒），默认 24 小时 */
    private long expireSeconds = 86400;
}
