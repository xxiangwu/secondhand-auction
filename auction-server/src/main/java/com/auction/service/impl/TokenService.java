package com.auction.service.impl;


import com.auction.constant.AuthConstants;
import com.auction.constant.RedisConstants;
import com.auction.context.LoginUser;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

@Service
@RequiredArgsConstructor
public class TokenService {

    private final StringRedisTemplate stringRedisTemplate;
    /**
     * 从请求头提取 Bearer Token（没有或格式不对返回 null）
     */
    public String extractToken(HttpServletRequest request) {
        String authHeader = request.getHeader(AuthConstants.AUTHORIZATION_HEADER);
        if (!StringUtils.hasText(authHeader) || !authHeader.startsWith(AuthConstants.BEARER_PREFIX)) {
            return null;
        }
        String token = authHeader.substring(AuthConstants.BEARER_PREFIX.length()).trim();
        return StringUtils.hasText(token) ? token : null;
    }

    /**
     * 登录成功：生成随机 Token 并写入 Redis（Hash + 用户活跃 Token Set）
     */
    public String createToken(LoginUser loginUser) {
        String token = UUID.randomUUID().toString().replace("-", "");
        String tokenKey = RedisConstants.LOGIN_TOKEN_KEY + token;
        String userTokensKey = RedisConstants.LOGIN_USER_TOKENS_KEY + loginUser.getUserId();
        // 避坑点：StringRedisTemplate 的 Hash key 和 value 都必须是 String，不能直接塞 Long 或枚举！
        Map<String, String> userMap = new HashMap<>();
        userMap.put("userId", String.valueOf(loginUser.getUserId()));
        userMap.put("username", loginUser.getUsername());
        userMap.put("role", loginUser.getRole().name());
        stringRedisTemplate.opsForHash().putAll(tokenKey, userMap);
        stringRedisTemplate.expire(tokenKey, RedisConstants.LOGIN_TOKEN_TTL, TimeUnit.MINUTES);
        stringRedisTemplate.opsForSet().add(userTokensKey, token);
        stringRedisTemplate.expire(userTokensKey, RedisConstants.LOGIN_TOKEN_TTL, TimeUnit.MINUTES);
        return token;
    }

    /**
     * 主动退出登录：只注销当前这一个 Token
     */
    public void removeToken(String token, Long userId) {
        if (StringUtils.hasText(token)) {
            stringRedisTemplate.delete(RedisConstants.LOGIN_TOKEN_KEY + token);
        }
        if (userId != null && StringUtils.hasText(token)) {
            stringRedisTemplate.opsForSet().remove(RedisConstants.LOGIN_USER_TOKENS_KEY + userId, token);
        }
    }
    /**
     * 强制踢下线（禁用账号 / 修改密码）：清除该用户所有活跃 Token
     */
    public void kickOutUser(Long userId) {
        if (userId == null) {
            return;
        }
        String userTokensKey = RedisConstants.LOGIN_USER_TOKENS_KEY + userId;
        Set<String> tokens = stringRedisTemplate.opsForSet().members(userTokensKey);
        if (tokens != null && !tokens.isEmpty()) {
            List<String> tokenKeys = new ArrayList<>();
            for (String token : tokens) {
                tokenKeys.add(RedisConstants.LOGIN_TOKEN_KEY + token);
            }
            stringRedisTemplate.delete(tokenKeys);
        }
        stringRedisTemplate.delete(userTokensKey);
    }
}




