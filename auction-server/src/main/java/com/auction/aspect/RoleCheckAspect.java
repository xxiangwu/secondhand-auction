package com.auction.aspect;

import com.auction.annotation.RequireRole;
import com.auction.context.LoginUser;
import com.auction.context.UserContext;
import com.auction.enumeration.ResultCode;
import com.auction.enumeration.UserRole;
import com.auction.exception.BusinessException;
import org.aspectj.lang.JoinPoint;
import org.aspectj.lang.annotation.Aspect;
import org.aspectj.lang.annotation.Before;
import org.aspectj.lang.reflect.MethodSignature;
import org.springframework.core.annotation.AnnotationUtils;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.lang.reflect.Method;
import java.util.Arrays;

/**
 * RBAC 角色权限校验切面：配合 @RequireRole 注解拦截无权限调用。
 */
@Aspect
@Order(1)
@Component
public class RoleCheckAspect {

    @Before("@within(com.auction.annotation.RequireRole) || @annotation(com.auction.annotation.RequireRole)")
    public void checkRole(JoinPoint joinPoint) {
        Method method = ((MethodSignature) joinPoint.getSignature()).getMethod();
        RequireRole requireRole = AnnotationUtils.findAnnotation(method, RequireRole.class);
        if (requireRole == null) {
            requireRole = AnnotationUtils.findAnnotation(joinPoint.getTarget().getClass(), RequireRole.class);
        }
        if (requireRole == null || requireRole.value().length == 0) {
            return;
        }

        LoginUser currentUser = UserContext.get();
        if (currentUser == null || currentUser.getRole() == null) {
            throw new BusinessException(ResultCode.UNAUTHORIZED);
        }
        UserRole currentRole = currentUser.getRole();
        boolean allowed = Arrays.asList(requireRole.value()).contains(currentRole);
        if (!allowed) {
            throw new BusinessException(ResultCode.FORBIDDEN,
                    "当前角色 [" + currentRole.name() + "] 无权执行此操作");
        }
    }
}
