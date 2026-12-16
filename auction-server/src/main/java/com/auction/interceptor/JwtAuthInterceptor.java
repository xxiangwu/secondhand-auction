package com.auction.interceptor;

import com.auction.constant.AuthConstants;
import com.auction.constant.MessageConstants;
import com.auction.context.LoginUser;
import com.auction.context.UserContext;
import com.auction.enumeration.ResultCode;
import com.auction.exception.BusinessException;
import com.auction.utils.JwtUtil;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.servlet.HandlerInterceptor;

/**
 * 统一 JWT 登录态拦截器（方案 A）。
 * <p>
 * 拦截 /user/** 与 /admin/** 下非公开接口，解析 Token 写入 UserContext；
 * 管理端接口的角色隔离由 @RequireRole AOP 切面完成。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class JwtAuthInterceptor implements HandlerInterceptor {

    private final JwtUtil jwtUtil;

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        // 放行 CORS 预检请求
        if ("OPTIONS".equalsIgnoreCase(request.getMethod())) {
            return true;
        }
        String authHeader = request.getHeader(AuthConstants.AUTHORIZATION_HEADER);
        if (!StringUtils.hasText(authHeader) || !authHeader.startsWith(AuthConstants.BEARER_PREFIX)) {
            throw new BusinessException(ResultCode.UNAUTHORIZED);
        }
        String token = authHeader.substring(AuthConstants.BEARER_PREFIX.length()).trim();
        try {
            LoginUser loginUser = jwtUtil.parseToken(token);
            UserContext.set(loginUser);
            return true;
        } catch (Exception ex) {
            log.debug("Token 校验失败: {}", ex.getMessage());
            throw new BusinessException(ResultCode.UNAUTHORIZED, MessageConstants.LOGIN_INVALID_EXPIRE);
        }
    }

    @Override
    public void afterCompletion(HttpServletRequest request, HttpServletResponse response, Object handler, Exception ex) {
        UserContext.clear();
    }
}
