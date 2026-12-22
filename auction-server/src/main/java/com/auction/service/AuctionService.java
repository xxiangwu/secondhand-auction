package com.auction.service;

import com.auction.dto.AuctionBidDTO;
import com.auction.dto.UserDepositPageQueryDTO;
import com.auction.result.PageResult;
import com.auction.vo.AuctionBidVO;
import com.auction.vo.AuctionDepositVO;
import com.auction.vo.BidPageQueryVO;
import com.auction.vo.UserDepositVO;

public interface AuctionService {
    AuctionDepositVO payDeposit(Long itemId);

    AuctionBidVO bid(Long itemId, AuctionBidDTO auctionBidDTO);

    PageResult<BidPageQueryVO> page(Long itemId, Integer page, Integer pageSize);

    PageResult<UserDepositVO> myDeposits(UserDepositPageQueryDTO userDepositPageQueryDTO);
}
