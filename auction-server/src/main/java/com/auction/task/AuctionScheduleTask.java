package com.auction.task;

import com.auction.entity.AuctionDeposit;
import com.auction.entity.Item;
import com.auction.enumeration.ItemStatus;
import com.auction.enumeration.SaleMode;
import com.auction.mapper.AuctionDepositMapper;
import com.auction.mapper.ItemMapper;
import com.auction.service.UserOrderService;
import com.auction.service.UserWalletService;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.List;

@Component
@Slf4j
public class AuctionScheduleTask {

    @Autowired
    private ItemMapper itemMapper;
    @Autowired
    private UserOrderService userOrderService;
    @Autowired
    private AuctionDepositMapper auctionDepositMapper;
    @Autowired
    private UserWalletService userWalletService;

    /** 每 15 秒扫描已到结拍时间的竞拍商品（命中 idx_auction_end 索引） */
    @Scheduled(cron = "0/15 * * * * ?")
    public void settleExpiredAuctions() {
        List<Item> expiredItems = itemMapper.selectList(
                new LambdaQueryWrapper<Item>()
                        .eq(Item::getSaleMode, SaleMode.AUCTION.getCode())
                        .eq(Item::getStatus, ItemStatus.AUCTIONING.name())
                        .le(Item::getAuctionEndTime, LocalDateTime.now()));
        for (Item item : expiredItems) {
            try {
                userOrderService.settleAuctionItem(item.getId());
            } catch (Exception e) {
                log.error("竞拍商品结拍异常, itemId={}", item.getId(), e);
            }
        }
    }

    /** 每 2 分钟兜底补偿异常漏退的保证金（依赖状态 CAS + 流水唯一索引保证幂等） */
    @Scheduled(cron = "0 */2 * * * ?")
    public void compensatePendingDepositRefunds() {
        List<AuctionDeposit> deposits = auctionDepositMapper.selectPendingRefundDeposits();
        for (AuctionDeposit deposit : deposits) {
            try {
                userWalletService.refundSingleDepositWithTx(deposit, "系统定时补偿退还保证金");
            } catch (Exception e) {
                log.error("补偿退还保证金失败, depositNo={}, userId={}",
                        deposit.getDepositNo(), deposit.getUserId(), e);
            }
        }
    }
}
