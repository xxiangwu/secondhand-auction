package com.auction.service.impl.admin;

import com.auction.constant.MessageConstants;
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
import com.auction.result.PageResult;
import com.auction.service.AuditItemService;
import com.auction.vo.AdminItemVO;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;

@Service
public class AuditItemServiceImpl implements AuditItemService {

    @Autowired
    private ItemMapper itemMapper;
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
        return itemMapper.getAuditItem(id);
    }

    /**
     * 商品审核
     * @param id
     * @param auditDTO
     */
    @Override
    public void audit(Long id, AuditDTO auditDTO) {

        //判断审核不通过时审核理由是否为空
        if (!auditDTO.isApproved() && !StringUtils.hasText(auditDTO.getAuditRemark())) {
            throw new BusinessException(ResultCode.BAD_REQUEST, MessageConstants.AUDIT_REMARK_NOT_NULL);
        }

        Item item = itemMapper.selectById(id);
        if (item == null){
            throw new BusinessException(ResultCode.ITEM_NOT_FOUND);
        }
        if (!ItemStatus.PENDING_AUDIT.name().equals(item.getStatus())) {
            throw new BusinessException(ResultCode.ITEM_STATUS_INVALID);
        }

        LocalDateTime now = LocalDateTime.now();
        LambdaUpdateWrapper<Item> updateWrapper = new LambdaUpdateWrapper<>();
        updateWrapper.eq(Item::getId, id).eq(Item::getStatus, ItemStatus.PENDING_AUDIT.name())
                .set(Item::getAuditorId, UserContext.getCurrentUserId())
                .set(Item::getAuditRemark, auditDTO.getAuditRemark());
        if (!auditDTO.isApproved()){
            updateWrapper.set(Item::getStatus, ItemStatus.REJECTED.name());
        }else if (SaleMode.fromCode(item.getSaleMode()) == SaleMode.FIXED_PRICE) {
            updateWrapper.set(Item::getStatus, ItemStatus.ON_SALE.name());
        }else{
            updateWrapper.set(Item::getStatus, ItemStatus.AUCTIONING.name())
                    .set(Item::getAuctionStartTime, now)
                    .set(Item::getAuctionEndTime, now.plusMinutes(item.getAuctionDurationMinutes()));
        }
        int rows = itemMapper.update(null, updateWrapper);
        if (rows == 0){
            throw new BusinessException(ResultCode.ITEM_STATUS_INVALID);
        }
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
            //TODO: 退还保证金
        }
    }




}

