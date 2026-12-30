package com.auction.service.impl.user;

import com.auction.cache.CacheClient;
import com.auction.constant.MessageConstants;
import com.auction.constant.MqConstants;
import com.auction.constant.RedisConstants;
import com.auction.context.UserContext;
import com.auction.dto.AuctionBidDTO;
import com.auction.dto.UserDepositPageQueryDTO;
import com.auction.entity.AuctionBid;
import com.auction.entity.AuctionDeposit;
import com.auction.entity.Item;
import com.auction.enumeration.DepositStatus;
import com.auction.enumeration.ItemStatus;
import com.auction.enumeration.ResultCode;
import com.auction.enumeration.SaleMode;
import com.auction.exception.BusinessException;
import com.auction.mapper.AuctionBidMapper;
import com.auction.mapper.AuctionDepositMapper;
import com.auction.mapper.ItemMapper;
import com.auction.mq.MqMessageProducer;
import com.auction.result.PageResult;
import com.auction.service.AuctionService;
import com.auction.service.UserWalletService;
import com.auction.utils.RedisIDWorker;
import com.auction.vo.AuctionBidVO;
import com.auction.vo.AuctionDepositVO;
import com.auction.vo.BidPageQueryVO;
import com.auction.vo.UserDepositVO;
import com.auction.websocket.AuctionWebSocket;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.concurrent.TimeUnit;

@Service
public class AuctionServiceImpl implements AuctionService {


    @Autowired
    private ItemMapper itemMapper;
    @Autowired
    private AuctionDepositMapper auctionDepositMapper;
    @Autowired
    private UserWalletService userWalletService;
    @Autowired
    private AuctionBidMapper auctionBidMapper;
    @Autowired
    private CacheClient cacheClient;
    @Autowired
    private RedisIDWorker redisIDWorker;
    @Autowired
    private RedissonClient redissonClient;
    @Autowired
    private TransactionTemplate transactionTemplate;

    @Autowired
    private MqMessageProducer mqMessageProducer;


    /**
     * 缴纳保证金
     * @return
     */
    @Override
    @Transactional
    public AuctionDepositVO payDeposit(Long itemId) {
        // 1. 查询商品并校验竞拍状态、结拍时间、非卖家本人
        Item item = itemMapper.selectOne(
                new LambdaQueryWrapper<Item>().eq(Item::getId, itemId).last("FOR UPDATE"));
        validateAuctionItemStatus(item);
        Long userId = UserContext.getCurrentUserId();
        Long exists = auctionDepositMapper.selectCount(
                new LambdaQueryWrapper<AuctionDeposit>()
                        .eq(AuctionDeposit::getItemId, itemId)
                        .eq(AuctionDeposit::getUserId, userId));
        if (exists > 0) {
            throw new BusinessException(ResultCode.CONFLICT, MessageConstants.DEPOSIT_ALREADY_PAID);
        }
        BigDecimal depositAmount = item.getDepositAmount();
        String depositNo = "DEP-" + redisIDWorker.nextId("deposit");
        AuctionDeposit deposit = AuctionDeposit.builder()
                .depositNo(depositNo)
                .itemId(itemId)
                .userId(userId)
                .amount(depositAmount)
                .status(DepositStatus.FROZEN.name())
                .build();
        try {
            auctionDepositMapper.insert(deposit);
        } catch (DuplicateKeyException e) {
            throw new BusinessException(ResultCode.CONFLICT, MessageConstants.DEPOSIT_ALREADY_PAID);
        }

        // 3. 同一事务内：钱包可用余额划转到冻结余额 + 写流水（余额不足会抛异常并整体回滚）
        userWalletService.freezeDeposit(userId, depositNo, depositAmount, "缴纳竞拍保证金-" + item.getTitle());
        // 4. 返回保证金单据
        return AuctionDepositVO.builder()
                .depositNo(depositNo)
                .itemId(itemId)
                .amount(depositAmount)
                .status(DepositStatus.FROZEN.name())
                .build();
    }

    /**
     * 买家提交竞拍出价
     * @param itemId
     * @param auctionBidDTO
     * @return
     */
    @Override
    public AuctionBidVO bid(Long itemId, AuctionBidDTO auctionBidDTO) {
        BigDecimal bidAmount = auctionBidDTO.getBidAmount();
        if (bidAmount == null || bidAmount.compareTo(BigDecimal.ZERO) <= 0 || bidAmount.scale() > 2) {
            throw new BusinessException(ResultCode.BAD_REQUEST, MessageConstants.INVALID_BID_AMOUNT);
        }
        Long userId = UserContext.getCurrentUserId();
        //用redisson分布式锁
        RLock lock = redissonClient.getLock(RedisConstants.LOCK_AUCTION_BID_KEY + itemId);
        boolean isLock;
        try{
            isLock = lock.tryLock(3, TimeUnit.SECONDS);
        }catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new BusinessException(ResultCode.CONFLICT, "系统繁忙，请重试");
        }
        if (!isLock) {
            throw new BusinessException(ResultCode.CONFLICT, "当前出价人数过多，请稍后重试");
        }
        AuctionBidVO result;
        try {
            // 事务在 execute 内部开启并在返回前提交，提交完才会进 finally 释放锁！
            result = transactionTemplate.execute(status -> doBid(itemId, userId, bidAmount));
        } finally {
            if (lock.isHeldByCurrentThread()) {
                lock.unlock();
            }
        }
        if (result != null && Integer.valueOf(1).equals(result.getTriggeredExtension())) {
            mqMessageProducer.sendDelayAfterCommit(MqConstants.AUCTION_SETTLE_TOPIC, String.valueOf(itemId), String.valueOf(itemId), result.getAuctionEndTime().plusSeconds(1));
        }
        if (result != null){
            AuctionWebSocket.broadcast(itemId, result);}
        return result;

    }

    /**
     * 获取竞拍商品出价列表
     * @param itemId
     * @param pageCode
     * @param pageSize
     * @return
     */
    @Override
    public PageResult<BidPageQueryVO> page(Long itemId, Integer pageCode, Integer pageSize) {
        Page<BidPageQueryVO> page = new Page<>(pageCode, pageSize);
        auctionBidMapper.bidPageQuery(page,itemId);
        return new PageResult<>(page.getTotal(), page.getRecords());
    }

    /**
     * 分页查询用户的保证金记录
     * @param userDepositPageQueryDTO
     * @return
     */
    @Override
    public PageResult<UserDepositVO> myDeposits(UserDepositPageQueryDTO userDepositPageQueryDTO) {
        Page<UserDepositVO> page = new Page<>(userDepositPageQueryDTO.getPage(), userDepositPageQueryDTO.getPageSize());
        auctionDepositMapper.myDeposits(page,UserContext.getCurrentUserId(), userDepositPageQueryDTO);
        return new PageResult<>(page.getTotal(), page.getRecords());
    }


    /**
     * 检验竞拍商品状态
     */
    private void validateAuctionItemStatus(Item item) {
        // 1. 查询商品并校验竞拍状态、结拍时间、非卖家本人
        if (item == null) {
            throw new BusinessException(ResultCode.ITEM_NOT_FOUND);
        }
        SaleMode saleMode = SaleMode.fromCode(item.getSaleMode());
        if (!SaleMode.AUCTION.equals(saleMode)
                || !ItemStatus.AUCTIONING.name().equals(item.getStatus())
                || item.getAuctionEndTime() == null
                || !LocalDateTime.now().isBefore(item.getAuctionEndTime())) {
            throw new BusinessException(ResultCode.AUCTION_NOT_ACTIVE);
        }
        Long userId = UserContext.getCurrentUserId();
        if (item.getSellerId().equals(userId)) {
            throw new BusinessException(ResultCode.AUCTION_SELF_BID_FORBIDDEN);
        }

    }

    private AuctionBidVO doBid(Long itemId, Long userId, BigDecimal bidAmount) {
        LocalDateTime now = LocalDateTime.now();
        // 1. 悲观锁锁住商品行：同一件商品的并发出价在此排队
        Item item = itemMapper.selectOne(
                new LambdaQueryWrapper<Item>()
                        .eq(Item::getId, itemId)
                        .last("FOR UPDATE"));
        if (item == null) {
            throw new BusinessException(ResultCode.ITEM_NOT_FOUND);
        }
        validateAuctionItemStatus(item);
        // 3. 校验已缴纳保证金（状态必须是 FROZEN）
        Long depositCount = auctionDepositMapper.selectCount(
                new LambdaQueryWrapper<AuctionDeposit>()
                        .eq(AuctionDeposit::getItemId, itemId)
                        .eq(AuctionDeposit::getUserId, userId)
                        .eq(AuctionDeposit::getStatus, DepositStatus.FROZEN.name()));
        if (depositCount == 0) {
            throw new BusinessException(ResultCode.AUCTION_DEPOSIT_REQUIRED);
        }
        // 4. 校验出价金额（首次 >= 起拍价；后续 >= 当前最高价 + 最小加价幅度）
        if (item.getCurrentBidPrice() == null) {
            BigDecimal minBid = item.getStartPrice();
            if (bidAmount.compareTo(minBid) < 0) {
                throw new BusinessException(ResultCode.AUCTION_BID_TOO_LOW,
                        "首次出价不能低于起拍价 " + minBid);
            }
        } else {
            BigDecimal minBid = item.getCurrentBidPrice().add(item.getBidIncrement());
            if (bidAmount.compareTo(minBid) < 0) {
                throw new BusinessException(ResultCode.AUCTION_BID_TOO_LOW,
                        "当前最高价 " + item.getCurrentBidPrice() + "，请至少出价 " + minBid);
            }
        }
        // 5. 防偷塔延时：距离结拍 <= 60 秒时，结拍时间延长 2 分钟
        int triggeredExtension = 0;
        LocalDateTime newEndTime = item.getAuctionEndTime();
        int newExtendCount = item.getExtendCount() == null ? 0 : item.getExtendCount();
        if (Duration.between(now, item.getAuctionEndTime()).compareTo(Duration.ofSeconds(60)) <= 0) {
            triggeredExtension = 1;
            newEndTime = item.getAuctionEndTime().plusMinutes(2);
            newExtendCount += 1;
        }
        // 6. 更新商品当前最高价、领先者、出价次数、结拍时间
        int newBidCount = (item.getBidCount() == null ? 0 : item.getBidCount()) + 1;
        itemMapper.update(null, new LambdaUpdateWrapper<Item>()
                .eq(Item::getId, itemId)
                .set(Item::getCurrentBidPrice, bidAmount)
                .set(Item::getCurrentBidderId, userId)
                .set(Item::getBidCount, newBidCount)
                .set(Item::getAuctionEndTime, newEndTime)
                .set(Item::getExtendCount, newExtendCount));
        // 7. 写入出价记录（uk_item_bid_amount 唯一索引兜底防同价撞单）
        AuctionBid bid = AuctionBid.builder()
                .itemId(itemId)
                .bidderId(userId)
                .bidAmount(bidAmount)
                .triggeredExtension(triggeredExtension)
                .build();
        try {
            auctionBidMapper.insert(bid);
        } catch (DuplicateKeyException e) {
            throw new BusinessException(ResultCode.AUCTION_BID_CONFLICT);
        }
        cacheClient.deleteAfterCommit(RedisConstants.CACHE_ITEM_KEY + itemId);
        // 8. 返回最新出价快照
        return AuctionBidVO.builder()
                .bidId(bid.getId())
                .itemId(itemId)
                .currentBidPrice(bidAmount)
                .bidCount(newBidCount)
                .triggeredExtension(triggeredExtension)
                .auctionEndTime(newEndTime)
                .build();
    }
}
