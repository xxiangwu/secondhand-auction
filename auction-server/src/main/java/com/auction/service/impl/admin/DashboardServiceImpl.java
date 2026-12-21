package com.auction.service.impl.admin;

import com.auction.dto.OperationLogPageQueryDTO;
import com.auction.entity.Item;
import com.auction.entity.OperationLog;
import com.auction.entity.SysUser;
import com.auction.entity.TradeOrder;
import com.auction.enumeration.ItemStatus;
import com.auction.enumeration.UserRole;
import com.auction.mapper.ItemMapper;
import com.auction.mapper.OperationLogMapper;
import com.auction.mapper.SysUserMapper;
import com.auction.mapper.TradeOrderMapper;
import com.auction.result.PageResult;
import com.auction.service.DashboardService;
import com.auction.vo.DashboardOverviewVO;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

@Service
public class DashboardServiceImpl implements DashboardService {

    @Autowired
    private ItemMapper itemMapper;
    @Autowired
    private SysUserMapper sysUserMapper;
    @Autowired
    private TradeOrderMapper tradeOrderMapper;

    @Autowired
    private OperationLogMapper operationLogMapper;




    /**
     *
     * @return
     */
    @Override
    public DashboardOverviewVO overview() {
        LocalDateTime todayStart = LocalDate.now().atStartOfDay(); // 今天 00:00:00
        LocalDateTime tomorrowStart = todayStart.plusDays(1);      // 明天 00:00:00
        // 1. 商品状态统计（Item 有 @TableLogic，会自动拼 deleted = 0）
        Long pendingAuditItems = itemMapper.selectCount(
                new LambdaQueryWrapper<Item>().eq(Item::getStatus, ItemStatus.PENDING_AUDIT.name()));
        Long onSaleItems = itemMapper.selectCount(
                new LambdaQueryWrapper<Item>().eq(Item::getStatus, ItemStatus.ON_SALE.name()));
        Long auctioningItems = itemMapper.selectCount(
                new LambdaQueryWrapper<Item>().eq(Item::getStatus, ItemStatus.AUCTIONING.name()));
        // 2. 今日新增普通用户数
        Long todayNewUsers = sysUserMapper.selectCount(
                new LambdaQueryWrapper<SysUser>()
                        .eq(SysUser::getRole, UserRole.USER.name())
                        .ge(SysUser::getCreateTime, todayStart)
                        .lt(SysUser::getCreateTime, tomorrowStart));
        // 3. 今日订单总数
        Long todayOrderCount = tradeOrderMapper.selectCount(
                new LambdaQueryWrapper<TradeOrder>()
                        .ge(TradeOrder::getCreateTime, todayStart)
                        .lt(TradeOrder::getCreateTime, tomorrowStart));
        // 4. 今日已支付成交额
        BigDecimal todayTurnover = tradeOrderMapper.sumTurnover(todayStart, tomorrowStart);
        return DashboardOverviewVO.builder()
                .pendingAuditItems(pendingAuditItems)
                .onSaleItems(onSaleItems)
                .auctioningItems(auctioningItems)
                .todayNewUsers(todayNewUsers)
                .todayOrderCount(todayOrderCount)
                .todayTurnover(todayTurnover)
                .build();
    }

    /**
     * @param operationLogPageQueryDTO
     * @return
     */
    @Override
    public PageResult<OperationLog> auditLogs(OperationLogPageQueryDTO operationLogPageQueryDTO) {

        Page<OperationLog> page = new Page<>(operationLogPageQueryDTO.getPage(), operationLogPageQueryDTO.getPageSize());
        LambdaQueryWrapper<OperationLog> queryWrapper = new LambdaQueryWrapper<>();
        queryWrapper.eq(StringUtils.hasText(operationLogPageQueryDTO.getModule()), OperationLog::getModule, operationLogPageQueryDTO.getModule())
                .eq(operationLogPageQueryDTO.getOperatorId() != null, OperationLog::getOperatorId, operationLogPageQueryDTO.getOperatorId())
                .eq(operationLogPageQueryDTO.getSuccess() != null, OperationLog::getSuccess, operationLogPageQueryDTO.getSuccess())
                .orderByDesc(OperationLog::getCreateTime)
                .orderByDesc(OperationLog::getId);
        operationLogMapper.selectPage(page, queryWrapper);
        return new PageResult<>(page.getTotal(), page.getRecords());
    }
}

