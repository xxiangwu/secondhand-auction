package com.auction.service.impl.user;

import com.auction.constant.MessageConstants;
import com.auction.context.UserContext;
import com.auction.dto.LedgerPageQueryDTO;
import com.auction.dto.RechargeDTO;
import com.auction.entity.AuctionDeposit;
import com.auction.entity.UserWallet;
import com.auction.entity.WalletLedger;
import com.auction.enumeration.DepositStatus;
import com.auction.enumeration.LedgerBizType;
import com.auction.enumeration.ResultCode;
import com.auction.exception.BusinessException;
import com.auction.mapper.AuctionDepositMapper;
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
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;


@Service
public class UserWalletServiceImpl implements UserWalletService {

    @Autowired
    private UserWalletMapper userWalletMapper;
    @Autowired
    private WalletLedgerMapper walletLedgerMapper;

    @Autowired
    private AuctionDepositMapper auctionDepositMapper;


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
                .availableBalance(newAvailableBalance)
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


    /**
     * 退还商品保证金
     * @param itemId
     * @param excludeUserId
     * @param remark
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public void refundItemDeposits(Long itemId, Long excludeUserId, String remark) {
        // 1. 查出该商品下所有冻结中的保证金（按 userId 升序防死锁）
        List<AuctionDeposit> deposits = auctionDepositMapper.selectList(
                new LambdaQueryWrapper<AuctionDeposit>()
                        .eq(AuctionDeposit::getItemId, itemId)
                        .eq(AuctionDeposit::getStatus, DepositStatus.FROZEN.name())
                        .ne(excludeUserId != null, AuctionDeposit::getUserId, excludeUserId)
                        .orderByAsc(AuctionDeposit::getUserId)
        );
        LocalDateTime now = LocalDateTime.now();
        for (AuctionDeposit deposit : deposits) {
            // 2. CAS 把保证金状态从 FROZEN 改为 REFUNDED（防重复退还）
            int rows = auctionDepositMapper.update(null, new LambdaUpdateWrapper<AuctionDeposit>()
                    .eq(AuctionDeposit::getId, deposit.getId())
                    .eq(AuctionDeposit::getStatus, DepositStatus.FROZEN.name())
                    .set(AuctionDeposit::getStatus, DepositStatus.REFUNDED.name())
                    .set(AuctionDeposit::getRefundTime, now));
            if (rows == 0) {
                continue; // 已经被别的流程退过了，跳过
            }
            // 3. 悲观锁锁住该用户的钱包，冻结余额减少、可用余额增加
            UserWallet wallet = userWalletMapper.selectOne(new LambdaQueryWrapper<UserWallet>()
                    .eq(UserWallet::getUserId, deposit.getUserId())
                    .last("FOR UPDATE"));
            BigDecimal amount = deposit.getAmount();
            BigDecimal newAvailable = wallet.getAvailableBalance().add(amount);
            BigDecimal newFrozen = wallet.getFrozenBalance().subtract(amount);
            userWalletMapper.update(null, new LambdaUpdateWrapper<UserWallet>()
                    .eq(UserWallet::getUserId, deposit.getUserId())
                    .set(UserWallet::getAvailableBalance, newAvailable)
                    .set(UserWallet::getFrozenBalance, newFrozen));
            // 4. 写资金流水（严格对照 DESIGN.md 记账规则）
            WalletLedger ledger = WalletLedger.builder()
                    .userId(deposit.getUserId())
                    .bizNo(deposit.getDepositNo())
                    .bizType(LedgerBizType.UNFREEZE_REFUND.name())
                    .amount(amount)
                    .availableChange(amount)          // 可用 +amount
                    .frozenChange(amount.negate())    // 冻结 -amount
                    .availableBalanceAfter(newAvailable)
                    .frozenBalanceAfter(newFrozen)
                    .remark(remark)
                    .build();
            walletLedgerMapper.insert(ledger);
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void freezeDeposit(Long userId, String depositNo, BigDecimal amount, String remark) {
        // 1. 悲观锁锁住用户钱包行
        UserWallet wallet = userWalletMapper.selectOne(
                new LambdaQueryWrapper<UserWallet>()
                        .eq(UserWallet::getUserId, userId)
                        .last("FOR UPDATE"));
        if (wallet == null) {
            throw new BusinessException(ResultCode.NOT_FOUND, MessageConstants.WALLET_ACCOUNT_NOT_EXIST);
        }

        // 2. 校验可用余额是否足够
        if (wallet.getAvailableBalance().compareTo(amount) < 0) {
            throw new BusinessException(ResultCode.WALLET_INSUFFICIENT_BALANCE);
        }

        // 3. 可用减少，冻结增加
        BigDecimal newAvailable = wallet.getAvailableBalance().subtract(amount);
        BigDecimal newFrozen = wallet.getFrozenBalance().add(amount);
        userWalletMapper.update(null, new LambdaUpdateWrapper<UserWallet>()
                .eq(UserWallet::getUserId, userId)
                .set(UserWallet::getAvailableBalance, newAvailable)
                .set(UserWallet::getFrozenBalance, newFrozen));

        // 4. 写 FREEZE_DEPOSIT 资金流水
        WalletLedger ledger = WalletLedger.builder()
                .userId(userId)
                .bizNo(depositNo)
                .bizType(LedgerBizType.FREEZE_DEPOSIT.name())
                .amount(amount)
                .availableChange(amount.negate())   // 可用 -amount
                .frozenChange(amount)               // 冻结 +amount
                .availableBalanceAfter(newAvailable)
                .frozenBalanceAfter(newFrozen)
                .remark(remark)
                .build();
        walletLedgerMapper.insert(ledger);
    }



}
