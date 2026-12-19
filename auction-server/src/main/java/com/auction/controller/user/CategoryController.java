package com.auction.controller.user;


import com.auction.constant.StatusConstants;
import com.auction.entity.Category;
import com.auction.result.Result;
import com.auction.service.CategoryService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@Tag(name = "用户端-商品分类接口")
@RestController("userCategoryController")
@RequestMapping("/user/category")
public class CategoryController {

    @Autowired
    private CategoryService categoryService;

    @Operation(summary = "获取商品分类列表")
    @GetMapping("/list")
    public Result<List<Category>> list(){
        List<Category> categoryList = categoryService.list(StatusConstants.ENABLED);
        return Result.success(categoryList);

    }

}
