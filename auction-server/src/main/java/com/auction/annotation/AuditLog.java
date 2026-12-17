package com.auction.annotation;

import com.auction.enumeration.LogModule;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 自定义 AOP 操作审计日志注解。
 * 标注在关键业务接口（如商品审核、强制下架、封禁账号）上，自动落库 operation_log。
 */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
@Documented
public @interface AuditLog {

    /** 业务模块，如 ITEM_AUDIT / USER_ADMIN / ORDER / AUCTION */
    LogModule value();

    /** 具体操作动作描述 */
    String action();
}
