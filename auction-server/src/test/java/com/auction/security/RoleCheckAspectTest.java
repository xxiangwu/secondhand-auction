package com.auction.security;

import com.auction.annotation.RequireRole;
import com.auction.aspect.RoleCheckAspect;
import com.auction.context.LoginUser;
import com.auction.context.UserContext;
import com.auction.enumeration.ResultCode;
import com.auction.enumeration.UserRole;
import com.auction.exception.BusinessException;
import org.aspectj.lang.JoinPoint;
import org.aspectj.lang.reflect.MethodSignature;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Method;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class RoleCheckAspectTest {

    private final RoleCheckAspect aspect = new RoleCheckAspect();

    @AfterEach
    void tearDown() {
        UserContext.clear();
    }

    @Test
    void userRoleShouldBeRejectedForAdminEndpoint() throws Exception {
        UserContext.set(new LoginUser(4L, "buyer01", UserRole.USER));
        JoinPoint joinPoint = mockJoinPointForAdminEndpoint();

        BusinessException ex = assertThrows(BusinessException.class, () -> aspect.checkRole(joinPoint));
        assertEquals(ResultCode.FORBIDDEN.getCode(), ex.getCode());
    }

    @Test
    void adminRoleShouldBeAllowedForAdminEndpoint() throws Exception {
        UserContext.set(new LoginUser(1L, "admin", UserRole.ADMIN));
        JoinPoint joinPoint = mockJoinPointForAdminEndpoint();

        assertDoesNotThrow(() -> aspect.checkRole(joinPoint));
    }

    private JoinPoint mockJoinPointForAdminEndpoint() throws NoSuchMethodException {
        Method method = AdminOnlyTarget.class.getMethod("adminAction");
        MethodSignature signature = mock(MethodSignature.class);
        when(signature.getMethod()).thenReturn(method);

        JoinPoint joinPoint = mock(JoinPoint.class);
        when(joinPoint.getSignature()).thenReturn(signature);
        when(joinPoint.getTarget()).thenReturn(new AdminOnlyTarget());
        return joinPoint;
    }

    static class AdminOnlyTarget {
        @RequireRole(UserRole.ADMIN)
        public void adminAction() {
        }
    }
}
