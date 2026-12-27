package com.auction.mapper;

import com.auction.dto.UserDepositPageQueryDTO;
import com.auction.entity.AuctionDeposit;
import com.auction.vo.UserDepositVO;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import org.apache.ibatis.annotations.Param;

import java.util.List;

public interface AuctionDepositMapper extends BaseMapper<AuctionDeposit> {
    Page<UserDepositVO> myDeposits (Page<UserDepositVO> page, @Param("userId") Long userId, @Param("userDepositPageQueryDTO") UserDepositPageQueryDTO userDepositPageQueryDTO);

    /** 查询已结拍/下架超 1 分钟仍处于 FROZEN 状态、需要补偿退还的保证金（排除成交商品的中标者） */
    List<AuctionDeposit> selectPendingRefundDeposits();
}
