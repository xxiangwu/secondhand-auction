package com.auction.service;

import com.auction.dto.CategoryDTO;
import com.auction.dto.CategoryPageQueryDTO;
import com.auction.entity.Category;
import com.auction.result.PageResult;

import java.util.List;

public interface CategoryService {
    Long save(CategoryDTO categoryDTO);

    void update(CategoryDTO categoryDTO);

    PageResult<Category> page(CategoryPageQueryDTO categoryPageQueryDTO);

    void startOrStop(Integer status, Long id);

    void deleteById(Long id);

    List<Category> list(Integer status);
}
