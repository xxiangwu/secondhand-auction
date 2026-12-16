package com.auction.config;

import com.auction.interceptor.JwtAuthInterceptor;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.servlet.config.annotation.CorsRegistry;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

@Configuration
@RequiredArgsConstructor
public class WebMvcConfig implements WebMvcConfigurer {

    private final JwtAuthInterceptor jwtAuthInterceptor;

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        // 统一 JWT 登录拦截器（方案 A）：解析 Token 写入 UserContext，管理端接口再由 @RequireRole 校验角色
        registry.addInterceptor(jwtAuthInterceptor)
                .addPathPatterns("/user/**", "/admin/**")
                .excludePathPatterns(
                        // 用户端公开接口：注册、登录、分类列表、市场商品分页与详情、商品出价历史
                        "/user/user/register",
                        "/user/user/login",
                        "/user/category/list",
                        "/user/item/page",
                        "/user/item/*",
                        "/user/auction/*/bids",
                        // 管理端公开接口：后台登录
                        "/admin/auth/login"
                );
    }

    @Override
    public void addCorsMappings(CorsRegistry registry) {
        registry.addMapping("/**")
                .allowedOriginPatterns("*")
                .allowedMethods("GET", "POST", "PUT", "DELETE", "PATCH", "OPTIONS")
                .allowedHeaders("*")
                .allowCredentials(true)
                .maxAge(3600);
    }
}
