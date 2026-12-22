package com.auction.mapper;

import com.auction.dto.UserDepositPageQueryDTO;
import com.auction.entity.AuctionDeposit;
import com.auction.vo.UserDepositVO;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import org.apache.ibatis.annotations.Param;

public interface AuctionDepositMapper extends BaseMapper<AuctionDeposit> {
    Page<UserDepositVO> myDeposits (Page<UserDepositVO> page, @Param("userId") Long userId, @Param("userDepositPageQueryDTO") UserDepositPageQueryDTO userDepositPageQueryDTO);
}
