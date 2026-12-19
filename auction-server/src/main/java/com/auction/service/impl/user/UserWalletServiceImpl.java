package com.auction.service.impl.user;

import com.auction.constant.MessageConstants;
import com.auction.context.UserContext;
import com.auction.dto.LedgerPageQueryDTO;
import com.auction.dto.RechargeDTO;
import com.auction.entity.UserWallet;
import com.auction.entity.WalletLedger;
import com.auction.enumeration.LedgerBizType;
import com.auction.enumeration.ResultCode;
import com.auction.exception.BusinessException;
import com.auction.mapper.UserWalletMapper;
import com.auction.mapper.WalletLedgerMapper;
import com.auction.result.PageResult;
import com.auction.service.UserWalletService;
import com.auction.vo.LedgerPageQueryVO;
import com.auction.vo.RechargeVO;
import com.auction.vo.UserWalletVO;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import org.springframework.beans.BeanUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;


@Service
public class UserWalletServiceImpl implements UserWalletService {

    @Autowired
    private UserWalletMapper userWalletMapper;
    @Autowired
    private WalletLedgerMapper walletLedgerMapper;


    /**
     * 获取用户个人钱包余额
     * @return
     */
    @Override
    public UserWalletVO getBalance() {
        Long userId = UserContext.getCurrentUserId();
        UserWallet userWallet = userWalletMapper.selectOne(
                new LambdaQueryWrapper<UserWallet>().eq(UserWallet::getUserId, userId));
        if (userWallet == null) {
            throw new BusinessException(ResultCode.NOT_FOUND, MessageConstants.WALLET_ACCOUNT_NOT_EXIST);
        }

        UserWalletVO userWalletVO = new UserWalletVO();
        BeanUtils.copyProperties(userWallet, userWalletVO);
        return userWalletVO;

    }

    /**
     * 模拟充值
     * @param  rechargeDTO
     * @return rechargeVO
     */
    @Override
    @Transactional
    public RechargeVO recharge(RechargeDTO rechargeDTO) {
        BigDecimal amount = rechargeDTO == null ? null : rechargeDTO.getAmount();
        if (amount == null || amount.compareTo(BigDecimal.ZERO) <= 0 || amount.scale() > 2) {
            throw new BusinessException(ResultCode.BAD_REQUEST, MessageConstants.RECHARGE_AMOUNT_INVALID);
        }
        Long userId = UserContext.getCurrentUserId();
        UserWallet userWallet = userWalletMapper.selectOne(
                new LambdaQueryWrapper<UserWallet>().eq(UserWallet::getUserId, userId)
                        .last("FOR UPDATE"));
        if (userWallet == null) {
            throw new BusinessException(ResultCode.NOT_FOUND, MessageConstants.WALLET_ACCOUNT_NOT_EXIST);
        }
        BigDecimal newAvailableBalance = userWallet.getAvailableBalance().add(amount);
        LambdaUpdateWrapper<UserWallet> updateWrapper = new LambdaUpdateWrapper<>();
        updateWrapper.eq(UserWallet::getUserId, userId)
                .set(UserWallet::getAvailableBalance, newAvailableBalance);
        userWalletMapper.update(null, updateWrapper);
        // 添加流水
        String bizNo = "RCG-" + UUID.randomUUID().toString().replace("-", "");
        WalletLedger ledger = WalletLedger.builder()
                .userId(userId)
                .bizNo(bizNo)
                .bizType(LedgerBizType.RECHARGE.name())
                .amount(amount)
                .availableChange(amount)
                .frozenChange(BigDecimal.ZERO)
                .availableBalanceAfter(newAvailableBalance)
                .frozenBalanceAfter(userWallet.getFrozenBalance())
                .remark(StringUtils.hasText(rechargeDTO.getRemark()) ? rechargeDTO.getRemark() : "模拟充值")
                .build();
        walletLedgerMapper.insert(ledger);
        return RechargeVO.builder()
                .availableBalance(userWallet.getAvailableBalance())
                .frozenBalance(userWallet.getFrozenBalance())
                .build();
    }

    /**
     * 分页查询资金流水
     * @param ledgerPageQueryDTO
     * @return
     */
    @Override
    public PageResult<LedgerPageQueryVO> page(LedgerPageQueryDTO ledgerPageQueryDTO) {

        Page<WalletLedger> page = new Page<>(ledgerPageQueryDTO.getPage(), ledgerPageQueryDTO.getPageSize());
        Long userId = UserContext.getCurrentUserId();
        LambdaQueryWrapper<WalletLedger> queryWrapper = new LambdaQueryWrapper<WalletLedger>()
                .eq(WalletLedger::getUserId, userId)
                .eq(StringUtils.hasText(ledgerPageQueryDTO.getBizType()), WalletLedger::getBizType, ledgerPageQueryDTO.getBizType())
                .orderByDesc(WalletLedger::getCreateTime)
                .orderByAsc(WalletLedger::getId);
        walletLedgerMapper.selectPage(page, queryWrapper);
        List<LedgerPageQueryVO> records = page.getRecords().stream().map(walletLedger -> {
            LedgerPageQueryVO ledgerPageQueryVO = new LedgerPageQueryVO();
            BeanUtils.copyProperties(walletLedger, ledgerPageQueryVO);
            return ledgerPageQueryVO;
        }).toList();
        return new PageResult<>(page.getTotal(), records);
    }
}
