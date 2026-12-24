package com.auction.interceptor;

import com.auction.constant.RedisConstants;
import com.auction.context.LoginUser;
import com.auction.context.UserContext;
import com.auction.enumeration.UserRole;
import com.auction.service.impl.TokenService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.servlet.HandlerInterceptor;

import java.util.Map;
import java.util.concurrent.TimeUnit;

@Slf4j
@Component
@RequiredArgsConstructor
public class RefreshTokenInterceptor implements HandlerInterceptor {


    private final TokenService tokenService;


    private final StringRedisTemplate stringRedisTemplate;


    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        // 放行 CORS 预检请求
        if ("OPTIONS".equalsIgnoreCase(request.getMethod())) {
            return true;
        }
        String token = tokenService.extractToken(request);
        if (!StringUtils.hasText(token)) {
            return true;
        }
        //根据token获取redis中的用户
        String tokenKey = RedisConstants.LOGIN_TOKEN_KEY + token;
        Map<Object, Object> userMap = stringRedisTemplate.opsForHash().entries(tokenKey);
        if (userMap.isEmpty()) {
            return true;
        }
        Long userId = Long.valueOf((String) userMap.get("userId"));
        String username = (String) userMap.get("username");
        UserRole role = UserRole.valueOf((String) userMap.get("role"));
        UserContext.set(new LoginUser(userId, username, role));
        // 刷新有效期（活跃续期）
        stringRedisTemplate.expire(tokenKey, RedisConstants.LOGIN_TOKEN_TTL, TimeUnit.MINUTES);
        stringRedisTemplate.expire(RedisConstants.LOGIN_USER_TOKENS_KEY + userId,
                RedisConstants.LOGIN_TOKEN_TTL, TimeUnit.MINUTES);

        return true;
    }

    @Override
    public void afterCompletion(HttpServletRequest request, HttpServletResponse response, Object handler, Exception ex) {
        UserContext.clear();
    }
}
