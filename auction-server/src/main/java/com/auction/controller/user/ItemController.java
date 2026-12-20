package com.auction.controller.user;

import com.auction.annotation.RequireRole;
import com.auction.dto.ItemPageQueryDTO;
import com.auction.dto.UserItemDTO;
import com.auction.dto.UserItemEditDTO;
import com.auction.dto.UserItemPageQueryDTO;
import com.auction.enumeration.UserRole;
import com.auction.result.PageResult;
import com.auction.result.Result;
import com.auction.service.UserItemService;
import com.auction.vo.ItemPageQueryVO;
import com.auction.vo.UserItemPageQueryVO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "商品浏览与发布")
@RestController
@RequestMapping("/user/item")
public class ItemController {

    @Autowired
    private UserItemService userItemService;


    /**
     * 发布商品
     * @param userItemDTO
     * @return
     */
    @Operation(summary = "发布商品")
    @PostMapping
    @RequireRole(UserRole.USER)
    public Result<Long> save(@RequestBody UserItemDTO userItemDTO){
        Long id = userItemService.save(userItemDTO);

        return Result.success(id);
    }


    /**
     * 分页浏览在售商品
     */
    @Operation(summary = "分页浏览在售商品")
    @GetMapping("/page")
    public  Result<PageResult<ItemPageQueryVO>> page(ItemPageQueryDTO itemPageQueryDTO){
        PageResult<ItemPageQueryVO> pageResult = userItemService.page(itemPageQueryDTO);

        return Result.success(pageResult);
    }

    /**
     * 根据id查询商品详细信息
     */
    @Operation(summary = "根据id查询商品详细信息")
    @GetMapping("/{id}")
    public Result<ItemPageQueryVO> getById(@PathVariable Long id){
        ItemPageQueryVO itemPageQueryVO = userItemService.getById(id);

        return Result.success(itemPageQueryVO);
    }


    /**
     * 编辑商品并重新送审
     */
    @Operation(summary = "编辑商品并重新送审")
    @PutMapping
    @RequireRole(UserRole.USER)
    public Result<String> editAndReAudit(@RequestBody UserItemEditDTO userItemEditDTO){
        userItemService.Resave(userItemEditDTO);

        return Result.success();
    }

    /**
     * 主动下架商品
     */
    @Operation(summary = "主动下架商品")
    @PutMapping("/close/{id}")
    @RequireRole(UserRole.USER)
    public Result<String> close(@PathVariable Long id){

        userItemService.close(id);

        return Result.success();
    }


    /**
     * 分页查询个人发布的商品
     */
    @Operation(summary = "分页查询个人发布的商品")
    @RequireRole(UserRole.USER)
    @GetMapping("/my/page")
    public Result<PageResult<UserItemPageQueryVO>> myPage(UserItemPageQueryDTO userItemPageQueryDTO){
        PageResult<UserItemPageQueryVO> pageResult = userItemService.myPage(userItemPageQueryDTO);
        return Result.success(pageResult);
    }





}
