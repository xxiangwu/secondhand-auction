package com.auction.service.impl.admin;

import com.auction.cache.CacheClient;
import com.auction.constant.MessageConstants;
import com.auction.constant.MqConstants;
import com.auction.constant.RedisConstants;
import com.auction.context.UserContext;
import com.auction.dto.AdminItemPageQueryDTO;
import com.auction.dto.AuditDTO;
import com.auction.dto.ForceCloseDTO;
import com.auction.entity.Item;
import com.auction.enumeration.ItemStatus;
import com.auction.enumeration.ResultCode;
import com.auction.enumeration.SaleMode;
import com.auction.exception.BusinessException;
import com.auction.mapper.ItemMapper;
import com.auction.mq.MqMessageProducer;
import com.auction.result.PageResult;
import com.auction.service.AuditItemService;
import com.auction.service.UserWalletService;
import com.auction.vo.AdminItemVO;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import jakarta.annotation.Resource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;

@Service
public class AuditItemServiceImpl implements AuditItemService {

    @Autowired
    private ItemMapper itemMapper;
    @Autowired
    private UserWalletService userWalletService;

    @Resource
    private CacheClient cacheClient;

    @Autowired
    private MqMessageProducer mqMessageProducer;



    /**
     * 分页查询商品
     * @param adminItemPageQueryDTO
     * @return
     */
    @Override
    public PageResult<AdminItemVO> page(AdminItemPageQueryDTO adminItemPageQueryDTO) {

        Page<AdminItemVO> page = new Page<>(adminItemPageQueryDTO.getPage(), adminItemPageQueryDTO.getPageSize());

        itemMapper.adminItemPage(page, adminItemPageQueryDTO);


        return new PageResult<>(page.getTotal(), page.getRecords());
    }

    /**
     * 查询商品审核详情
     * @param id
     * @return
     */
    @Override
    public AdminItemVO getAuditItem(Long id) {
        if (id == null) {
            throw new BusinessException(ResultCode.ITEM_NOT_FOUND);
        }
        AdminItemVO adminItemVO = itemMapper.getAuditItem(id);
        if (adminItemVO == null) {
            throw new BusinessException(ResultCode.ITEM_NOT_FOUND);
        }
        return adminItemVO;
    }

    /**
     * 商品审核
     * @param id
     * @param auditDTO
     */
    @Override
    public void audit(Long id, AuditDTO auditDTO) {
        if (auditDTO == null || auditDTO.getApproved() == null) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "审核结果不能为空");
        }
        //判断审核不通过时审核理由是否为空
        if (!auditDTO.getApproved() && !StringUtils.hasText(auditDTO.getAuditRemark())) {
            throw new BusinessException(ResultCode.BAD_REQUEST, MessageConstants.AUDIT_REMARK_NOT_NULL);
        }

        Item item = itemMapper.selectById(id);
        if (item == null) {
            throw new BusinessException(ResultCode.ITEM_NOT_FOUND);
        }
        if (!ItemStatus.PENDING_AUDIT.name().equals(item.getStatus())) {
            throw new BusinessException(ResultCode.ITEM_STATUS_INVALID);
        }

        LocalDateTime now = LocalDateTime.now();
        LocalDateTime auctionEndTime = null;
        LambdaUpdateWrapper<Item> updateWrapper = new LambdaUpdateWrapper<>();
        updateWrapper.eq(Item::getId, id).eq(Item::getStatus, ItemStatus.PENDING_AUDIT.name())
                .set(Item::getAuditorId, UserContext.getCurrentUserId())
                .set(Item::getAuditRemark, auditDTO.getAuditRemark());
        if (!auditDTO.getApproved()) {
            updateWrapper.set(Item::getStatus, ItemStatus.REJECTED.name());
        } else {
            SaleMode saleMode = SaleMode.fromCode(item.getSaleMode());
            if (saleMode == SaleMode.FIXED_PRICE) {
                updateWrapper.set(Item::getStatus, ItemStatus.ON_SALE.name());
            } else if (saleMode == SaleMode.AUCTION) {
                if (item.getAuctionDurationMinutes() == null || item.getAuctionDurationMinutes() <= 0) {
                    throw new BusinessException(ResultCode.BAD_REQUEST, MessageConstants.INVALID_AUCTION_DURATION_TIME);
                }
                auctionEndTime = now.plusMinutes(item.getAuctionDurationMinutes());
                updateWrapper.set(Item::getStatus, ItemStatus.AUCTIONING.name())
                        .set(Item::getAuctionStartTime, now)
                        .set(Item::getAuctionEndTime, auctionEndTime);
            } else {
                throw new BusinessException(ResultCode.BAD_REQUEST, MessageConstants.INVALID_SALE_MODE);
            }
        }
        int rows = itemMapper.update(null, updateWrapper);
        if (rows == 0) {
            throw new BusinessException(ResultCode.ITEM_STATUS_INVALID);
        }
        if (auctionEndTime != null){
            mqMessageProducer.sendDelayAfterCommit(MqConstants.AUCTION_SETTLE_TOPIC, String.valueOf(id), String.valueOf(id), auctionEndTime.plusSeconds(1));
        }
        cacheClient.deleteAfterCommit(RedisConstants.CACHE_ITEM_KEY + id);
    }

    /**
     * 强制下架商品
     * @param id
     * @param forceCloseDTO
     */
    @Override
    @Transactional
    public void forceClose(Long id, ForceCloseDTO forceCloseDTO) {
        if (!StringUtils.hasText(forceCloseDTO.getReason())){
            throw new BusinessException(ResultCode.BAD_REQUEST, MessageConstants.FORCE_CLOSE_REASON_NOT_NULL);
        }

        Item item = itemMapper.selectOne(new LambdaQueryWrapper<Item>().eq(Item::getId, id).last("FOR UPDATE"));
        if (item == null){
            throw new BusinessException(ResultCode.ITEM_NOT_FOUND);
        }
        if (!ItemStatus.ON_SALE.name().equals(item.getStatus())
                && !ItemStatus.AUCTIONING.name().equals(item.getStatus())){
            throw new BusinessException(ResultCode.ITEM_STATUS_INVALID);
        }

        LambdaUpdateWrapper<Item> updateWrapper = new LambdaUpdateWrapper<>();
        updateWrapper.eq(Item::getId, id)
                .set(Item::getStatus, ItemStatus.CLOSED.name())
                .set(Item::getAuditRemark, forceCloseDTO.getReason())
                .set(Item::getAuditorId, UserContext.getCurrentUserId());
        itemMapper.update(null, updateWrapper);
        //竞拍中的商品要退还保证金
        if (ItemStatus.AUCTIONING.name().equals(item.getStatus())){
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    userWalletService.refundItemDepositsAsync(id, null, "商品被管理员强制下架退还保证金");
                }
            });
        }
        cacheClient.deleteAfterCommit(RedisConstants.CACHE_ITEM_KEY + id);
    }




}

