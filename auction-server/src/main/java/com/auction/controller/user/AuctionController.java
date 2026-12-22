package com.auction.controller.user;


import com.auction.annotation.RequireRole;
import com.auction.dto.AuctionBidDTO;
import com.auction.dto.UserDepositPageQueryDTO;
import com.auction.enumeration.UserRole;
import com.auction.result.PageResult;
import com.auction.result.Result;
import com.auction.service.AuctionService;
import com.auction.vo.AuctionBidVO;
import com.auction.vo.AuctionDepositVO;
import com.auction.vo.BidPageQueryVO;
import com.auction.vo.UserDepositVO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "限时竞价拍卖接口")
@RestController
@RequestMapping("/user/auction")
public class AuctionController {


    @Autowired
    private AuctionService auctionService;



    /**
     * 缴纳保证金
     */
    @Operation(summary = "缴纳保证金")
    @PostMapping("/{itemId}/deposit")
    @RequireRole(UserRole.USER)
    public Result<AuctionDepositVO> payDeposit(@PathVariable Long itemId) {

        AuctionDepositVO auctionDepositVO = auctionService.payDeposit(itemId);
        return Result.success(auctionDepositVO);
    }

    /**
     * 买家提交竞拍出价
     */
    @Operation(summary = "买家提交竞拍出价")
    @PostMapping("/{itemId}/bid")
    @RequireRole(UserRole.USER)
    public Result<AuctionBidVO> bid(@PathVariable Long itemId, @Valid @RequestBody AuctionBidDTO auctionBidDTO) {
        AuctionBidVO auctionBidVO = auctionService.bid(itemId, auctionBidDTO);

        return Result.success(auctionBidVO);
    }


    /**
     * 分页查看商品出价历史
     */
    @Operation(summary = "分页查看商品出价历史")
    @GetMapping("/{itemId}/bids")
    public Result<PageResult<BidPageQueryVO>> page(@PathVariable Long itemId, @RequestParam(defaultValue = "1") Integer page,
                                                   @RequestParam(defaultValue = "10") Integer pageSize){
        PageResult<BidPageQueryVO> pageResult = auctionService.page(itemId, page, pageSize);
        return Result.success(pageResult);
    }


    /**
     * 查询我的保证金记录
     */
    @Operation(summary = "查询我的保证金记录")
    @GetMapping("/my/deposits")
    @RequireRole(UserRole.USER)
    public Result<PageResult<UserDepositVO>> myDeposits(UserDepositPageQueryDTO userDepositPageQueryDTO){
        PageResult<UserDepositVO> pageResult = auctionService.myDeposits(userDepositPageQueryDTO);
        return Result.success(pageResult);
    }

}
