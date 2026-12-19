package com.auction.aspect;

import com.auction.annotation.AuditLog;
import com.auction.context.LoginUser;
import com.auction.context.UserContext;
import com.auction.entity.OperationLog;
import com.auction.mapper.OperationLogMapper;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.util.Arrays;

/**
 * 关键业务操作审计切面：自动记录耗时、操作人、请求参数与结果到 operation_log 表。
 * 审计日志写入异常会被兜底捕获，绝不影响主业务流程。
 */
@Slf4j
@Aspect
@Order(2)
@Component
@RequiredArgsConstructor
public class AuditLogAspect {

    private static final int MAX_PARAM_LENGTH = 900;
    private static final int MAX_ERROR_LENGTH = 450;

    private final OperationLogMapper operationLogMapper;

    @Around("@annotation(auditLog)")
    public Object recordAuditLog(ProceedingJoinPoint joinPoint, AuditLog auditLog) throws Throwable {
        long start = System.currentTimeMillis();
        boolean success = true;
        String errorMsg = null;
        try {
            return joinPoint.proceed();
        } catch (Throwable ex) {
            success = false;
            errorMsg = truncate(ex.getMessage(), MAX_ERROR_LENGTH);
            throw ex;
        } finally {
            long costMs = System.currentTimeMillis() - start;
            saveLogSafely(joinPoint, auditLog, success, errorMsg, costMs);
        }
    }

    private void saveLogSafely(ProceedingJoinPoint joinPoint, AuditLog auditLog,
                               boolean success, String errorMsg, long costMs) {
        try {
            LoginUser user = UserContext.get();
            String uri = null;
            ServletRequestAttributes attrs = (ServletRequestAttributes) RequestContextHolder.getRequestAttributes();
            if (attrs != null) {
                HttpServletRequest request = attrs.getRequest();
                uri = request.getMethod() + " " + request.getRequestURI();
            }
            OperationLog record = new OperationLog();
            if (user != null) {
                record.setOperatorId(user.getUserId());
                record.setOperatorRole(user.getRole().name());
            }
            record.setModule(auditLog.value().name());
            record.setAction(auditLog.action());
            record.setRequestUri(uri);
            record.setRequestParams(truncate(Arrays.toString(joinPoint.getArgs()), MAX_PARAM_LENGTH));
            record.setSuccess(success ? 1 : 0);
            record.setErrorMessage(errorMsg);
            record.setCostMs(costMs);
            operationLogMapper.insert(record);
        } catch (Exception e) {
            log.warn("写入操作审计日志失败（不影响主业务）: {}", e.getMessage());
        }
    }

    private String truncate(String text, int maxLen) {
        if (text == null) {
            return null;
        }
        return text.length() <= maxLen ? text : text.substring(0, maxLen) + "...";
    }
}
