package com.auction.config;

import com.auction.interceptor.LoginInterceptor;
import com.auction.interceptor.RefreshTokenInterceptor;
import com.fasterxml.jackson.datatype.jsr310.deser.LocalDateTimeDeserializer;
import com.fasterxml.jackson.datatype.jsr310.ser.LocalDateTimeSerializer;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.jackson.Jackson2ObjectMapperBuilderCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.servlet.config.annotation.CorsRegistry;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

@Configuration
@RequiredArgsConstructor
public class WebMvcConfig implements WebMvcConfigurer {



    private final RefreshTokenInterceptor refreshTokenInterceptor;

    private final LoginInterceptor loginInterceptor;



    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    public Jackson2ObjectMapperBuilderCustomizer jacksonCustomizer() {
        DateTimeFormatter formatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
        return builder -> builder
                // 返回给前端时，LocalDateTime 转成 2026-12-17 12:09:09
                .serializerByType(LocalDateTime.class, new LocalDateTimeSerializer(formatter))
                // 前端传时间过来时，也按这个格式解析
                .deserializerByType(LocalDateTime.class, new LocalDateTimeDeserializer(formatter));
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        // 登录拦截器：解析 Token 写入 UserContext，管理端接口再由 @RequireRole 校验角色
        registry.addInterceptor(loginInterceptor)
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
                ).order(1);
        registry.addInterceptor(refreshTokenInterceptor).addPathPatterns("/**").order(0);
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
