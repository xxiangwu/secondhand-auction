package com.auction.service;

import com.auction.dto.LedgerPageQueryDTO;
import com.auction.dto.RechargeDTO;
import com.auction.entity.AuctionDeposit;
import com.auction.result.PageResult;
import com.auction.vo.LedgerPageQueryVO;
import com.auction.vo.RechargeVO;
import com.auction.vo.UserWalletVO;

import java.math.BigDecimal;

public interface UserWalletService {



    UserWalletVO getBalance();

    RechargeVO recharge(RechargeDTO rechargeDTO);

    PageResult<LedgerPageQueryVO> page(LedgerPageQueryDTO ledgerPageQueryDTO);

    void refundItemDeposits(Long itemId, Long excludeUserId, String remark);

    void refundItemDepositsAsync(Long itemId, Long excludeUserId, String remark);

    void refundSingleDepositWithTx(AuctionDeposit deposit, String remark);

    void freezeDeposit(Long userId, String depositNo, BigDecimal amount, String remark);

    void payOrder(Long buyerId, Long itemId, String orderNo, BigDecimal depositDeducted, BigDecimal payableAmount);

    void forfeitDepositToSeller(Long buyerId, Long sellerId, Long itemId, String orderNo, BigDecimal depositAmount);

    void refundItemTotalAmount(Long buyerId, Long itemId, String orderNo,
                               Integer saleMode, BigDecimal totalAmount, String remark);

    void settleSeller(Long sellerId, String orderNo, BigDecimal totalAmount, String remark);
}
