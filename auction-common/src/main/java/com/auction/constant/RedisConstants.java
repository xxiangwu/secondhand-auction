package com.auction.constant;

public class RedisConstants {

    private RedisConstants() {
    }
    /** 登录态 Hash：login:token:{token} -> {userId, username, role} */
    public static final String LOGIN_TOKEN_KEY = "login:token:";
    /** 用户活跃 Token 集合 Set：login:user:tokens:{userId} -> Set<token>（用于禁用账号/改密一键踢下线） */
    public static final String LOGIN_USER_TOKENS_KEY = "login:user:tokens:";
    /** 登录态有效期（分钟） */
    public static final long LOGIN_TOKEN_TTL = 30L;
}
