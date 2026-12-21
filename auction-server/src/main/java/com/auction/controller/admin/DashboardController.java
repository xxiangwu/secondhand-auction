package com.auction.controller.admin;


import com.auction.annotation.RequireRole;
import com.auction.dto.OperationLogPageQueryDTO;
import com.auction.entity.OperationLog;
import com.auction.enumeration.UserRole;
import com.auction.result.PageResult;
import com.auction.result.Result;
import com.auction.service.DashboardService;
import com.auction.vo.DashboardOverviewVO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "工作台数据与审计")
@RestController
@RequestMapping("/admin/dashboard")
@RequireRole(UserRole.ADMIN)
public class DashboardController {

    @Autowired
    private DashboardService dashboardService;


    /**
     * 查询平台工作台运营总览
     */
    @Operation(summary = "查询平台工作台运营总览")
    @GetMapping("/overview")
    public Result<DashboardOverviewVO> overview() {
        DashboardOverviewVO overviewVO = dashboardService.overview();
        return Result.success(overviewVO);

    }


    /**
     * 分页查询后台操作日志
     */
    @Operation(summary = "分页查询后台操作日志")
    @GetMapping("/audit-logs")
    public Result<PageResult<OperationLog>> auditLogs(OperationLogPageQueryDTO operationLogPageQueryDTO) {

        PageResult<OperationLog> pageResult = dashboardService.auditLogs(operationLogPageQueryDTO);
        return Result.success(pageResult);
    }
}
