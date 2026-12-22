package com.auction.service;

import com.auction.dto.LedgerPageQueryDTO;
import com.auction.dto.RechargeDTO;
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

    void freezeDeposit(Long userId, String depositNo, BigDecimal amount, String remark);

}
