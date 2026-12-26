package com.auction.constant;

public class RedisConstants {

    private RedisConstants() {
    }
    /** 登录态 Hash：login:token:{token} -> {userId, username, role} */
    public static final String LOGIN_TOKEN_KEY = "login:token:";
    /** 用户活跃 Token 集合 Set：login:user:tokens:{userId} -> Set<token>（用于禁用账号/改密一键踢下线） */
    public static final String LOGIN_USER_TOKENS_KEY = "login:user:tokens:";
    /** 登录态有效期（分钟） */
    public static final Long LOGIN_TOKEN_TTL = 30L;

    //商品缓存
    public static final String CACHE_ITEM_KEY = "cache:item:";

    public static final Long CACHE_ITEM_TTL = 30L;

    public static final Long CACHE_NULL_TTL = 2L;

    //互斥锁
    public static final String LOCK_ITEM_KEY = "lock:item:";
    public static final Long LOCK_ITEM_TTL = 10L;

    //分类列表缓存
    public static final String CACHE_CATEGORY_LIST_KEY = "cache:category:list";
    public static final Long CACHE_CATEGORY_LIST_TTL = 30L;

    public static final String ID_WORKER_KEY = "icr:";
    public static final String LOCK_ITEM_BUY_KEY = "lock:item:buy:";
    public static final String LOCK_AUCTION_BID_KEY = "lock:auction:bid:";


}
