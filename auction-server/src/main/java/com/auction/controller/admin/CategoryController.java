package com.auction.controller.admin;

import com.auction.annotation.RequireRole;
import com.auction.dto.CategoryDTO;
import com.auction.dto.CategoryPageQueryDTO;
import com.auction.entity.Category;
import com.auction.enumeration.UserRole;
import com.auction.result.PageResult;
import com.auction.result.Result;
import com.auction.service.CategoryService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@Tag(name = "管理端-商品分类管理接口")
@RequireRole(value = {UserRole.ADMIN})
@Slf4j
@RestController("adminCategoryController")
@RequestMapping("/admin/category")
public class CategoryController {

    @Autowired
    private CategoryService categoryService;


    /**
     * 新增分类
     */
    @Operation(summary = "新增分类")
    @PostMapping
    public Result<Long> save(@Valid @RequestBody CategoryDTO categoryDTO) {
        Long id = categoryService.save(categoryDTO);
        return Result.success(id);
    }

    /**
     * 修改分类
     */
    @Operation(summary = "修改分类")
    @PutMapping
    public Result<String> update(@Valid @RequestBody CategoryDTO categoryDTO) {
        categoryService.update(categoryDTO);
        return Result.success();
    }

    /**
     * 分页查询分类
     */
    @Operation(summary = "分页查询分类")
    @GetMapping("/page")
    public Result<PageResult<Category>> page(CategoryPageQueryDTO categoryPageQueryDTO){
        log.info("分页查询分类: {}", categoryPageQueryDTO);
        PageResult<Category> pageResult = categoryService.page(categoryPageQueryDTO);
        return Result.success(pageResult);
    }

    /**
     * 启用禁用分类
     */
    @Operation(summary = "启用禁用分类")
    @PutMapping("/status/{status}")
    public Result<String> startOrStop(@PathVariable Integer status, Long id){
        log.info("启用禁用分类：{}", status);
        categoryService.startOrStop(status,id);
        return Result.success();
    }

    /**
     * 根据id删除分类
     */
    @Operation(summary = "根据id删除分类")
    @DeleteMapping
    public Result<String> delete(Long id){
        log.info("根据id删除分类：{}", id);
        categoryService.deleteById(id);
        return Result.success();
    }

    /**
     * 根据状态查询分类列表
     */
    @Operation(summary = "查询全部分类列表")
    @GetMapping("/list")
    public Result<List<Category>> list(Integer status){
        List<Category> list = categoryService.list(status);
        return Result.success(list);
    }


}
