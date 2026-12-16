package com.auction.context;

/**
 * 基于 ThreadLocal 保存当前请求线程的登录用户上下文。
 * 注意：必须在拦截器 afterCompletion 中调用 clear()，避免线程池复用导致内存泄漏与数据串号。
 */
public final class UserContext {

    private static final ThreadLocal<LoginUser> HOLDER = new ThreadLocal<>();

    private UserContext() {
    }

    public static void set(LoginUser loginUser) {
        HOLDER.set(loginUser);
    }

    public static LoginUser get() {
        return HOLDER.get();
    }

    public static Long getCurrentUserId() {
        LoginUser user = HOLDER.get();
        return user == null ? null : user.getUserId();
    }

    public static void clear() {
        HOLDER.remove();
    }
}
