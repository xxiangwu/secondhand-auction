package com.auction.service.impl.admin;

import com.auction.constant.StatusConstants;
import com.auction.dto.CategoryDTO;
import com.auction.dto.CategoryPageQueryDTO;
import com.auction.entity.Category;
import com.auction.entity.Item;
import com.auction.enumeration.ResultCode;
import com.auction.exception.BusinessException;
import com.auction.mapper.CategoryMapper;
import com.auction.mapper.ItemMapper;
import com.auction.result.PageResult;
import com.auction.service.CategoryService;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import org.springframework.beans.BeanUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.util.List;

@Service
public class CategoryServiceImpl implements CategoryService {

    @Autowired
    private CategoryMapper categoryMapper;
    @Autowired
    private ItemMapper itemMapper;

    /**
     * 新增分类
     * @param categoryDTO
     */
    @Override
    public void save(CategoryDTO categoryDTO) {
        Category category = new Category();
        BeanUtils.copyProperties(categoryDTO, category);
        category.setStatus(StatusConstants.ENABLED);
        categoryMapper.insert(category);

    }

    /**
     * 修改分类
     * @param categoryDTO
     */
    @Override
    public void update(CategoryDTO categoryDTO) {
        Category category = new Category();
        BeanUtils.copyProperties(categoryDTO, category);
        categoryMapper.updateById(category);
    }

    /**
     * 分页查询分类
     * @param categoryPageQueryDTO
     * @return
     */
    @Override
    public PageResult<Category> page(CategoryPageQueryDTO categoryPageQueryDTO) {
        Page<Category> page = new Page<>(categoryPageQueryDTO.getPage(), categoryPageQueryDTO.getPageSize());

        //组装分页查询条件
        LambdaQueryWrapper<Category> queryWrapper = new LambdaQueryWrapper<Category>()
                .like(StringUtils.hasText(categoryPageQueryDTO.getName()), Category::getName, categoryPageQueryDTO.getName())
                .eq(categoryPageQueryDTO.getStatus() != null, Category::getStatus, categoryPageQueryDTO.getStatus())
                .orderByAsc(Category::getSort)
                .orderByDesc(Category::getCreateTime);

        categoryMapper.selectPage(page, queryWrapper);

        return new PageResult<>(page.getTotal(), page.getRecords());
    }

    /**
     * 启用禁用分类
     * @param status
     * @param id
     */
    @Override
    public void startOrStop(Integer status, Long id) {
        Category category = Category.builder()
                .status(status)
                .id(id)
                .build();
        categoryMapper.updateById(category);
    }

    /**
     * 删除分类
     * @param id
     */
    @Override
    public void deleteById(Long id) {
        //判断当前分类下有没有关联商品
        Long count = itemMapper.selectCount(new LambdaQueryWrapper<Item>().eq(Item::getCategoryId, id));
        if (count > 0) {
            //当前分类下有商品，不能删除
            throw new BusinessException(ResultCode.CATEGORY_HAS_ITEMS);
        }
        categoryMapper.deleteById(id);
    }

    /**
     * 根据状态查询分类
     * @param status
     * @return
     */
    @Override
    public List<Category> list(Integer status) {

        LambdaQueryWrapper<Category> queryWrapper = new LambdaQueryWrapper<Category>()
                .eq(status != null, Category::getStatus, status)
                .orderByAsc(Category::getSort)
                .orderByDesc(Category::getCreateTime);

        return categoryMapper.selectList(queryWrapper);
    }


}
