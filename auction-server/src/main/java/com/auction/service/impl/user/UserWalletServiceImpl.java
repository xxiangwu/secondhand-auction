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
import com.auction.enumeration.SaleMode;
import com.auction.exception.BusinessException;
import com.auction.mapper.AuctionDepositMapper;
import com.auction.mapper.UserWalletMapper;
import com.auction.mapper.WalletLedgerMapper;
import com.auction.result.PageResult;
import com.auction.service.UserWalletService;
import com.auction.utils.RedisIDWorker;
import com.auction.vo.LedgerPageQueryVO;
import com.auction.vo.RechargeVO;
import com.auction.vo.UserWalletVO;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.BeanUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;


@Service
@Slf4j
public class UserWalletServiceImpl implements UserWalletService {

    @Autowired
    private UserWalletMapper userWalletMapper;
    @Autowired
    private WalletLedgerMapper walletLedgerMapper;

    @Autowired
    private AuctionDepositMapper auctionDepositMapper;
    @Autowired
    private RedisIDWorker redisIDWorker;

    @Autowired
    @Qualifier("refundExecutor")
    private ExecutorService refundExecutor;

    @Autowired
    private TransactionTemplate transactionTemplate;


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
        String bizNo = "RCG-" + redisIDWorker.nextId("recharge");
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
                .orderByDesc(WalletLedger::getId);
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
        for (AuctionDeposit deposit : deposits) {
            refundSingleDeposit(deposit, remark);
        }
    }

    @Override
    public void refundItemDepositsAsync(Long itemId, Long excludeUserId, String remark) {
        // 1. 查出该商品下所有冻结中的保证金（按 userId 升序防死锁）
        List<AuctionDeposit> deposits = auctionDepositMapper.selectList(
                new LambdaQueryWrapper<AuctionDeposit>()
                        .eq(AuctionDeposit::getItemId, itemId)
                        .eq(AuctionDeposit::getStatus, DepositStatus.FROZEN.name())
                        .ne(excludeUserId != null, AuctionDeposit::getUserId, excludeUserId)
                        .orderByAsc(AuctionDeposit::getUserId)
        );
        for (AuctionDeposit deposit : deposits){
            CompletableFuture.runAsync(() -> refundSingleDepositWithTx(deposit, remark),
                    refundExecutor).exceptionally(e -> {
                        log.error("异步退还保证金失败, depositNo={}, userId={}", deposit.getDepositNo(), deposit.getUserId(), e);
                        return null;
                    });
        }

    }

    @Override
    public void refundSingleDepositWithTx(AuctionDeposit deposit, String remark) {
        transactionTemplate.executeWithoutResult(status -> refundSingleDeposit(deposit, remark));
    }


    /**
     * 退还单个保证金
     */
    private void refundSingleDeposit(AuctionDeposit deposit, String remark) {
        int rows = auctionDepositMapper.update(null, new LambdaUpdateWrapper<AuctionDeposit>()
                .eq(AuctionDeposit::getId, deposit.getId())
                .eq(AuctionDeposit::getStatus, DepositStatus.FROZEN.name())
                .set(AuctionDeposit::getStatus, DepositStatus.REFUNDED.name())
                .set(AuctionDeposit::getRefundTime, LocalDateTime.now()));
        if (rows == 0) {
            return; // 已经被别的流程退过了，跳过
        }
        // 3. 悲观锁锁住该用户的钱包，冻结余额减少、可用余额增加
        UserWallet wallet = userWalletMapper.selectOne(new LambdaQueryWrapper<UserWallet>()
                .eq(UserWallet::getUserId, deposit.getUserId())
                .last("FOR UPDATE"));
        if (wallet == null) {
            throw new BusinessException(ResultCode.NOT_FOUND, MessageConstants.WALLET_ACCOUNT_NOT_EXIST);
        }

        // 2. 校验冻结余额是否足够
        BigDecimal amount = deposit.getAmount();
        if (wallet.getFrozenBalance().compareTo(amount) < 0) {
            throw new BusinessException(ResultCode.CONFLICT, MessageConstants.FROZEN_BALANCE_INSUFFICIENT);
        }
        BigDecimal newAvailable = wallet.getAvailableBalance().add(amount);
        BigDecimal newFrozen = wallet.getFrozenBalance().subtract(amount);
        userWalletMapper.update(null, new LambdaUpdateWrapper<UserWallet>()
                .eq(UserWallet::getUserId, deposit.getUserId())
                .set(UserWallet::getAvailableBalance, newAvailable)
                .set(UserWallet::getFrozenBalance, newFrozen));
        // 4. 写资金流水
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
        log.info("退还保证金成功, depositNo={}, userId={}, thread={}",
                deposit.getDepositNo(), deposit.getUserId(), Thread.currentThread().getName());
    }

    /**
     * 冻结保证金
     * @param userId
     * @param depositNo
     * @param amount
     * @param remark
     */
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


    @Override
    @Transactional(rollbackFor = Exception.class)
    public void payOrder(Long buyerId, Long itemId, String orderNo,
                         BigDecimal depositDeducted, BigDecimal payableAmount) {
        // 1. 悲观锁锁住买家钱包
        UserWallet wallet = userWalletMapper.selectOne(
                new LambdaQueryWrapper<UserWallet>()
                        .eq(UserWallet::getUserId, buyerId)
                        .last("FOR UPDATE"));
        if (wallet == null) {
            throw new BusinessException(ResultCode.NOT_FOUND, MessageConstants.WALLET_ACCOUNT_NOT_EXIST);
        }
        BigDecimal currentAvailable = wallet.getAvailableBalance();
        BigDecimal currentFrozen = wallet.getFrozenBalance();
        // 2. 竞拍中标单：先把冻结的保证金抵扣货款（FROZEN -> DEDUCTED，写 DEDUCT_DEPOSIT 流水）
        if (depositDeducted != null && depositDeducted.compareTo(BigDecimal.ZERO) > 0) {
            int depRows = auctionDepositMapper.update(null, new LambdaUpdateWrapper<AuctionDeposit>()
                    .eq(AuctionDeposit::getItemId, itemId)
                    .eq(AuctionDeposit::getUserId, buyerId)
                    .eq(AuctionDeposit::getStatus, DepositStatus.FROZEN.name())
                    .set(AuctionDeposit::getStatus, DepositStatus.DEDUCTED.name()));
            if (depRows == 0) {
                throw new BusinessException(ResultCode.CONFLICT, MessageConstants.DEPOSIT_STATUS_INVALID);
            }
            if (currentFrozen.compareTo(depositDeducted) < 0) {
                throw new BusinessException(ResultCode.CONFLICT, MessageConstants.FROZEN_BALANCE_INSUFFICIENT);
            }
            currentFrozen = currentFrozen.subtract(depositDeducted);
            walletLedgerMapper.insert(WalletLedger.builder()
                    .userId(buyerId)
                    .bizNo(orderNo)
                    .bizType(LedgerBizType.DEDUCT_DEPOSIT.name())
                    .amount(depositDeducted)
                    .availableChange(BigDecimal.ZERO)
                    .frozenChange(depositDeducted.negate())   // 冻结 -depositDeducted
                    .availableBalanceAfter(currentAvailable)
                    .frozenBalanceAfter(currentFrozen)
                    .remark("竞拍保证金抵扣货款")
                    .build());
        }
        // 3. 扣除应付货款/尾款（若保证金刚好等于中标价，payableAmount == 0，则无需再扣可用余额）
        if (payableAmount != null && payableAmount.compareTo(BigDecimal.ZERO) > 0) {
            if (currentAvailable.compareTo(payableAmount) < 0) {
                throw new BusinessException(ResultCode.WALLET_INSUFFICIENT_BALANCE);
            }
            currentAvailable = currentAvailable.subtract(payableAmount);
            walletLedgerMapper.insert(WalletLedger.builder()
                    .userId(buyerId)
                    .bizNo(orderNo)
                    .bizType(LedgerBizType.PAY_ORDER.name())
                    .amount(payableAmount)
                    .availableChange(payableAmount.negate())  // 可用 -payableAmount
                    .frozenChange(BigDecimal.ZERO)
                    .availableBalanceAfter(currentAvailable)
                    .frozenBalanceAfter(currentFrozen)
                    .remark("支付订单货款")
                    .build());
        }
        // 4. 一次性把最新可用/冻结余额写回钱包
        userWalletMapper.update(null, new LambdaUpdateWrapper<UserWallet>()
                .eq(UserWallet::getUserId, buyerId)
                .set(UserWallet::getAvailableBalance, currentAvailable)
                .set(UserWallet::getFrozenBalance, currentFrozen));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void forfeitDepositToSeller(Long buyerId, Long sellerId, Long itemId,
                                       String orderNo, BigDecimal depositAmount) {
        if (depositAmount == null || depositAmount.compareTo(BigDecimal.ZERO) <= 0) {
            return;
        }
        // 1. CAS 将保证金从 FROZEN 改为 FORFEITED（防重复罚没）
        int depRows = auctionDepositMapper.update(null, new LambdaUpdateWrapper<AuctionDeposit>()
                .eq(AuctionDeposit::getItemId, itemId)
                .eq(AuctionDeposit::getUserId, buyerId)
                .eq(AuctionDeposit::getStatus, DepositStatus.FROZEN.name())
                .set(AuctionDeposit::getStatus, DepositStatus.FORFEITED.name()));
        if (depRows == 0) {
            throw new BusinessException(ResultCode.CONFLICT);
        }
        // 2. 按 userId 升序悲观锁锁住买卖双方钱包（防死锁）
        Long firstUserId = Math.min(buyerId, sellerId);
        Long secondUserId = Math.max(buyerId, sellerId);
        UserWallet firstWallet = userWalletMapper.selectOne(
                new LambdaQueryWrapper<UserWallet>().eq(UserWallet::getUserId, firstUserId).last("FOR UPDATE"));
        UserWallet secondWallet = userWalletMapper.selectOne(
                new LambdaQueryWrapper<UserWallet>().eq(UserWallet::getUserId, secondUserId).last("FOR UPDATE"));
        UserWallet buyerWallet = buyerId.equals(firstUserId) ? firstWallet : secondWallet;
        UserWallet sellerWallet = sellerId.equals(firstUserId) ? firstWallet : secondWallet;
        if (buyerWallet == null || sellerWallet == null) {
            throw new BusinessException(ResultCode.NOT_FOUND, MessageConstants.WALLET_ACCOUNT_NOT_EXIST);
        }
        if (buyerWallet.getFrozenBalance().compareTo(depositAmount) < 0) {
            throw new BusinessException(ResultCode.CONFLICT);
        }
        // 3. 扣除买家冻结余额 + 写 FORFEIT_DEPOSIT 流水
        BigDecimal buyerNewFrozen = buyerWallet.getFrozenBalance().subtract(depositAmount);
        userWalletMapper.update(null, new LambdaUpdateWrapper<UserWallet>()
                .eq(UserWallet::getUserId, buyerId)
                .set(UserWallet::getFrozenBalance, buyerNewFrozen));
        walletLedgerMapper.insert(WalletLedger.builder()
                .userId(buyerId)
                .bizNo(orderNo)
                .bizType(LedgerBizType.FORFEIT_DEPOSIT.name())
                .amount(depositAmount)
                .availableChange(BigDecimal.ZERO)
                .frozenChange(depositAmount.negate())      // 买家冻结 -amount
                .availableBalanceAfter(buyerWallet.getAvailableBalance())
                .frozenBalanceAfter(buyerNewFrozen)
                .remark("竞拍中标违约，保证金已罚没")
                .build());

        // 4. 增加卖家可用余额 + 写 COMPENSATE_SELLER 流水
        BigDecimal sellerNewAvailable = sellerWallet.getAvailableBalance().add(depositAmount);
        userWalletMapper.update(null, new LambdaUpdateWrapper<UserWallet>()
                .eq(UserWallet::getUserId, sellerId)
                .set(UserWallet::getAvailableBalance, sellerNewAvailable));
        walletLedgerMapper.insert(WalletLedger.builder()
                .userId(sellerId)
                .bizNo(orderNo)
                .bizType(LedgerBizType.COMPENSATE_SELLER.name())
                .amount(depositAmount)
                .availableChange(depositAmount)            // 卖家可用 +amount
                .frozenChange(BigDecimal.ZERO)
                .availableBalanceAfter(sellerNewAvailable)
                .frozenBalanceAfter(sellerWallet.getFrozenBalance())
                .remark("买家竞拍违约，收到保证金赔付")
                .build());
    }

    /**
     * 卖家超时未发货退还买家totalAmount
     * @param itemId
     * @param buyerId
     * @param remark
     */
    @Override
    @Transactional
    public void refundItemTotalAmount(Long buyerId, Long itemId, String orderNo,
                                      Integer saleMode, BigDecimal totalAmount, String remark) {
        // 1. 竞拍单：把已抵扣的保证金状态改为 REFUNDED（钱已经合在 totalAmount 里下面一起退）
        if (SaleMode.fromCode(saleMode) == SaleMode.AUCTION) {
            auctionDepositMapper.update(null, new LambdaUpdateWrapper<AuctionDeposit>()
                    .eq(AuctionDeposit::getItemId, itemId)
                    .eq(AuctionDeposit::getUserId, buyerId)
                    .eq(AuctionDeposit::getStatus, DepositStatus.DEDUCTED.name())
                    .set(AuctionDeposit::getStatus, DepositStatus.REFUNDED.name())
                    .set(AuctionDeposit::getRefundTime, LocalDateTime.now()));
        }
        // 2. 悲观锁锁住买家钱包，可用余额全额退还 totalAmount
        UserWallet wallet = userWalletMapper.selectOne(
                new LambdaQueryWrapper<UserWallet>()
                        .eq(UserWallet::getUserId, buyerId)
                        .last("FOR UPDATE"));
        if (wallet == null) {
            throw new BusinessException(ResultCode.NOT_FOUND, MessageConstants.WALLET_ACCOUNT_NOT_EXIST);
        }
        BigDecimal newAvailable = wallet.getAvailableBalance().add(totalAmount);
        userWalletMapper.update(null, new LambdaUpdateWrapper<UserWallet>()
                .eq(UserWallet::getUserId, buyerId)
                .set(UserWallet::getAvailableBalance, newAvailable));
        // 3. 写 ORDER_REFUND 资金流水
        walletLedgerMapper.insert(WalletLedger.builder()
                .userId(buyerId)
                .bizNo(orderNo)
                .bizType(LedgerBizType.ORDER_REFUND.name())
                .amount(totalAmount)
                .availableChange(totalAmount)      // 可用 +totalAmount
                .frozenChange(BigDecimal.ZERO)
                .availableBalanceAfter(newAvailable)
                .frozenBalanceAfter(wallet.getFrozenBalance())
                .remark(remark)
                .build());

    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void settleSeller(Long sellerId, String orderNo, BigDecimal totalAmount, String remark) {
        // 1. 悲观锁锁住卖家钱包
        UserWallet wallet = userWalletMapper.selectOne(
                new LambdaQueryWrapper<UserWallet>()
                        .eq(UserWallet::getUserId, sellerId)
                        .last("FOR UPDATE"));
        if (wallet == null) {
            throw new BusinessException(ResultCode.NOT_FOUND, MessageConstants.WALLET_ACCOUNT_NOT_EXIST);
        }
        // 2. 卖家可用余额 +totalAmount
        BigDecimal newAvailable = wallet.getAvailableBalance().add(totalAmount);
        userWalletMapper.update(null, new LambdaUpdateWrapper<UserWallet>()
                .eq(UserWallet::getUserId, sellerId)
                .set(UserWallet::getAvailableBalance, newAvailable));
        // 3. 写 SETTLE_SELLER 资金流水
        walletLedgerMapper.insert(WalletLedger.builder()
                .userId(sellerId)
                .bizNo(orderNo)
                .bizType(LedgerBizType.SETTLE_SELLER.name())
                .amount(totalAmount)
                .availableChange(totalAmount)      // 卖家可用 +totalAmount
                .frozenChange(BigDecimal.ZERO)
                .availableBalanceAfter(newAvailable)
                .frozenBalanceAfter(wallet.getFrozenBalance())
                .remark(remark)
                .build());
    }


}
