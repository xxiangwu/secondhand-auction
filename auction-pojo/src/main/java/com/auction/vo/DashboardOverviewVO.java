package com.auction.vo;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;
import java.math.BigDecimal;

@Data
@AllArgsConstructor
@NoArgsConstructor
@Builder
public class DashboardOverviewVO implements Serializable {

    private Long pendingAuditItems;   // 待审核商品数
    private Long onSaleItems;         // 一口价在售商品数
    private Long auctioningItems;     // 正在竞拍中商品数
    private Long todayNewUsers;       // 今日新增用户数
    private Long todayOrderCount;     // 今日订单总数
    private BigDecimal todayTurnover; // 今日已支付成交额（元）
}
