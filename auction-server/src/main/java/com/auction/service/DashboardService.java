package com.auction.service;

import com.auction.dto.OperationLogPageQueryDTO;
import com.auction.entity.OperationLog;
import com.auction.result.PageResult;
import com.auction.vo.DashboardOverviewVO;

public interface DashboardService {
    DashboardOverviewVO overview();

    PageResult<OperationLog> auditLogs(OperationLogPageQueryDTO operationLogPageQueryDTO);
}
