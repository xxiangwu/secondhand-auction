package com.auction.mapper;

import com.auction.entity.AuctionBid;
import com.auction.vo.BidPageQueryVO;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import org.apache.ibatis.annotations.Param;

public interface AuctionBidMapper extends BaseMapper<AuctionBid> {
     Page<BidPageQueryVO> bidPageQuery(Page<BidPageQueryVO> page, @Param("itemId") Long itemId);
}
