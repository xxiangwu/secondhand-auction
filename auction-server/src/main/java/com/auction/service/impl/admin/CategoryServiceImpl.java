package com.auction.service.impl.admin;

import cn.hutool.core.util.StrUtil;
import cn.hutool.json.JSONUtil;
import com.auction.cache.CacheClient;
import com.auction.constant.MessageConstants;
import com.auction.constant.RedisConstants;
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
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.util.List;
import java.util.concurrent.TimeUnit;

@Service
public class CategoryServiceImpl implements CategoryService {

    @Autowired
    private CategoryMapper categoryMapper;
    @Autowired
    private ItemMapper itemMapper;
    @Autowired
    private StringRedisTemplate stringRedisTemplate;
    @Autowired
    private CacheClient cacheClient;

    /**
     * 新增分类
     * @param categoryDTO
     */
    @Override
    public Long save(CategoryDTO categoryDTO) {
        String name = categoryDTO.getName().trim();
        Long exists = categoryMapper.selectCount(new LambdaQueryWrapper<Category>().eq(Category::getName, name));
        if (exists > 0) {
            throw new BusinessException(ResultCode.CATEGORY_ALREADY_EXISTS);
        }
        Category category = Category.builder()
                .name(name)
                .sort(categoryDTO.getSort())
                .status(StatusConstants.ENABLED)
                .build();
        categoryMapper.insert(category);
        cacheClient.deleteAfterCommit(RedisConstants.CACHE_CATEGORY_LIST_KEY);
        return category.getId();
    }

    /**
     * 修改分类
     * @param categoryDTO
     */
    @Override
    public void update(CategoryDTO categoryDTO) {
        if (categoryDTO.getId() == null) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "分类ID不能为空");
        }
        Category existing = categoryMapper.selectById(categoryDTO.getId());
        if (existing == null) {
            throw new BusinessException(ResultCode.CATEGORY_NOT_FOUND);
        }
        String name = categoryDTO.getName().trim();
        Long dup = categoryMapper.selectCount(new LambdaQueryWrapper<Category>()
                .eq(Category::getName, name)
                .ne(Category::getId, categoryDTO.getId()));
        if (dup > 0) {
            throw new BusinessException(ResultCode.CATEGORY_ALREADY_EXISTS);
        }
        Category category = Category.builder()
                .id(categoryDTO.getId())
                .name(name)
                .sort(categoryDTO.getSort())
                .build();
        categoryMapper.updateById(category);
        cacheClient.deleteAfterCommit(RedisConstants.CACHE_CATEGORY_LIST_KEY);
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
        if (id == null) {
            throw new BusinessException(ResultCode.BAD_REQUEST, MessageConstants.INVALID_CATEGORY_ID);
        }
        if (status == null || (status != StatusConstants.ENABLED && status != StatusConstants.DISABLED)) {
            throw new BusinessException(ResultCode.BAD_REQUEST, MessageConstants.INVALID_CATEGORY_STATUS);
        }
        Category category = Category.builder()
                .status(status)
                .id(id)
                .build();
        int rows = categoryMapper.updateById(category);
        if (rows == 0) {
            throw new BusinessException(ResultCode.CATEGORY_NOT_FOUND);
        }
        cacheClient.deleteAfterCommit(RedisConstants.CACHE_CATEGORY_LIST_KEY);
    }

    /**
     * 删除分类
     * @param id
     */
    @Override
    public void deleteById(Long id) {
        if (id == null) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "分类ID不能为空");
        }
        if (categoryMapper.selectById(id) == null) {
            throw new BusinessException(ResultCode.CATEGORY_NOT_FOUND);
        }
        //判断当前分类下有没有关联商品
        Long count = itemMapper.selectCount(new LambdaQueryWrapper<Item>().eq(Item::getCategoryId, id));
        if (count > 0) {
            //当前分类下有商品，不能删除
            throw new BusinessException(ResultCode.CATEGORY_HAS_ITEMS);
        }
        categoryMapper.deleteById(id);
        cacheClient.deleteAfterCommit(RedisConstants.CACHE_CATEGORY_LIST_KEY);
    }

    /**
     * 根据状态查询分类
     * @param status
     * @return
     */
    @Override
    public List<Category> list(Integer status) {
        // 只有查询「启用分类列表」时走缓存（用户端高频接口）
        boolean useCache = status != null && status == StatusConstants.ENABLED;
        if (useCache) {
            String json = stringRedisTemplate.opsForValue().get(RedisConstants.CACHE_CATEGORY_LIST_KEY);
            if (StrUtil.isNotBlank(json)) {
                return JSONUtil.toList(json, Category.class);
            }
        }
        // 未命中缓存，或管理端查全部/禁用分类（status 为 null 或 0）-> 正常查库
        LambdaQueryWrapper<Category> queryWrapper = new LambdaQueryWrapper<Category>()
                .eq(status != null, Category::getStatus, status)
                .orderByAsc(Category::getSort)
                .orderByDesc(Category::getCreateTime);
        List<Category> categories = categoryMapper.selectList(queryWrapper);
        // 启用分类写回缓存（即使为空也会存成 "[]"，自动防穿透）
        if (useCache) {
            cacheClient.set(
                    RedisConstants.CACHE_CATEGORY_LIST_KEY,
                    categories,
                    RedisConstants.CACHE_CATEGORY_LIST_TTL,
                    TimeUnit.MINUTES
            );
        }
        return categories;
}
}
