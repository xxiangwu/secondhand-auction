package com.auction.controller.user;


import com.auction.annotation.RequireRole;
import com.auction.dto.LedgerPageQueryDTO;
import com.auction.dto.RechargeDTO;
import com.auction.enumeration.UserRole;
import com.auction.result.PageResult;
import com.auction.result.Result;
import com.auction.service.UserWalletService;
import com.auction.vo.LedgerPageQueryVO;
import com.auction.vo.RechargeVO;
import com.auction.vo.UserWalletVO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "用户模拟钱包管理")
@RestController
@RequestMapping("/user/wallet")
@RequireRole(UserRole.USER)
public class WalletController {


    @Autowired
    private UserWalletService userWalletService;

    /**
     * 查询钱包余额
     */
    @Operation(summary = "查询个人钱包余额")
    @GetMapping("/balance")
    public Result<UserWalletVO> getBalance() {

        UserWalletVO userWalletVO = userWalletService.getBalance();

        return Result.success(userWalletVO);

    }

    /**
     * 模拟钱包充值
     */
    @Operation(summary = "模拟钱包充值")
    @PostMapping("/recharge")
    public Result<RechargeVO> recharge(@RequestBody RechargeDTO rechargeDTO){
         RechargeVO rechargeVO = userWalletService.recharge(rechargeDTO);
         return Result.success(rechargeVO);
    }

    /**
     * 分页查询个人资金流水
     */
    @Operation(summary = "分页查询个人资金流水")
    @GetMapping("/ledgers")
    public Result<PageResult<LedgerPageQueryVO>> page(LedgerPageQueryDTO ledgerPageQueryDTO){
        PageResult<LedgerPageQueryVO> pageResult = userWalletService.page(ledgerPageQueryDTO);
        return Result.success(pageResult);
    }




}
