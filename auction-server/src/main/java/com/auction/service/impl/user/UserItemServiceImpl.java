package com.auction.service.impl.user;


import com.auction.cache.CacheClient;
import com.auction.constant.MessageConstants;
import com.auction.constant.RedisConstants;
import com.auction.constant.StatusConstants;
import com.auction.context.UserContext;
import com.auction.dto.ItemPageQueryDTO;
import com.auction.dto.UserItemDTO;
import com.auction.dto.UserItemEditDTO;
import com.auction.dto.UserItemPageQueryDTO;
import com.auction.entity.Category;
import com.auction.entity.Item;
import com.auction.enumeration.ItemStatus;
import com.auction.enumeration.ResultCode;
import com.auction.enumeration.SaleMode;
import com.auction.exception.BusinessException;
import com.auction.mapper.CategoryMapper;
import com.auction.mapper.ItemMapper;
import com.auction.result.PageResult;
import com.auction.service.UserItemService;
import com.auction.service.UserWalletService;
import com.auction.vo.ItemQueryVO;
import com.auction.vo.UserItemPageQueryVO;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.util.List;
import java.util.Set;
import java.util.concurrent.TimeUnit;

@Service
public class UserItemServiceImpl implements UserItemService {

    /** 公开市场允许按状态筛选的白名单，防止匿名查到待审核/已驳回/已下架商品 */
    private static final Set<String> PUBLIC_QUERY_STATUSES = Set.of(
            ItemStatus.ON_SALE.name(),
            ItemStatus.AUCTIONING.name(),
            ItemStatus.SOLD.name()
    );

    @Autowired
    private ItemMapper itemMapper;

    @Autowired
    private CategoryMapper categoryMapper;

    @Autowired
    private UserWalletService userWalletService;

    @Autowired
    private CacheClient cacheClient;


    /**发布商品
     * @param userItemDTO
     * @return
     */
    @Override
    public Long save(UserItemDTO userItemDTO) {
        //判断商品标题是否合法
        if (!StringUtils.hasText(userItemDTO.getTitle())) {
            throw new BusinessException(ResultCode.BAD_REQUEST, MessageConstants.INVALID_TITLE);
        }

        //判断商品出售模式
        SaleMode saleMode = SaleMode.fromCode(userItemDTO.getSaleMode());
        validateCategory(userItemDTO.getCategoryId());
        validateItemFields(saleMode, userItemDTO.getTitle(), userItemDTO.getFixedPrice(), userItemDTO.getStock(),
                userItemDTO.getStartPrice(), userItemDTO.getBidIncrement(), userItemDTO.getDepositAmount(), userItemDTO.getAuctionDurationMinutes());
        Item item;
        if (saleMode == SaleMode.FIXED_PRICE){
            item = Item.builder()
                    .title(userItemDTO.getTitle())
                    .sellerId(UserContext.getCurrentUserId())
                    .categoryId(userItemDTO.getCategoryId())
                    .description(userItemDTO.getDescription())
                    .saleMode(saleMode.getCode())
                    .coverImageUrl(userItemDTO.getCoverImageUrl())
                    .fixedPrice(userItemDTO.getFixedPrice())
                    .stock(userItemDTO.getStock())
                    .status(ItemStatus.PENDING_AUDIT.name()).build();
        }else{
            item = Item.builder()
                    .title(userItemDTO.getTitle())
                    .sellerId(UserContext.getCurrentUserId())
                    .categoryId(userItemDTO.getCategoryId())
                    .description(userItemDTO.getDescription())
                    .saleMode(saleMode.getCode())
                    .coverImageUrl(userItemDTO.getCoverImageUrl())
                    .startPrice(userItemDTO.getStartPrice())
                    .bidIncrement(userItemDTO.getBidIncrement())
                    .depositAmount(userItemDTO.getDepositAmount())
                    .auctionDurationMinutes(userItemDTO.getAuctionDurationMinutes())
                    .status(ItemStatus.PENDING_AUDIT.name()).build();
        }
        itemMapper.insert(item);
        Long id = item.getId();
        cacheClient.deleteAfterCommit(RedisConstants.CACHE_ITEM_KEY + id);
        return id;
    }


    /**
     * 分页查询在售商品
     * @param itemPageQueryDTO
     * @return
     */
    @Override
    public PageResult<ItemQueryVO> page(ItemPageQueryDTO itemPageQueryDTO) {
        if (StringUtils.hasText(itemPageQueryDTO.getStatus())
                && !PUBLIC_QUERY_STATUSES.contains(itemPageQueryDTO.getStatus())) {
            itemPageQueryDTO.setStatus(null);
        }

        Page<ItemQueryVO> page = new Page<>(itemPageQueryDTO.getPage(), itemPageQueryDTO.getPageSize());

        itemMapper.itemPageQuery(page, itemPageQueryDTO);

        return new PageResult<>(page.getTotal(), page.getRecords());

    }

    /**
     * 根据id查询商品详细信息
     * @param id
     * @return
     */
    @Override
    public ItemQueryVO getById(Long id) {
        //解决缓存穿透
        ItemQueryVO itemQueryVO = cacheClient.queryWithMutex(RedisConstants.CACHE_ITEM_KEY, id, ItemQueryVO.class, itemMapper::getById, RedisConstants.CACHE_ITEM_TTL, TimeUnit.MINUTES);
        if (itemQueryVO == null){
            throw new BusinessException(ResultCode.ITEM_NOT_FOUND);
        }
        // 未审核或已驳回的商品仅允许卖家本人查看
        if (ItemStatus.PENDING_AUDIT.name().equals(itemQueryVO.getStatus())
                || ItemStatus.REJECTED.name().equals(itemQueryVO.getStatus())) {
            Long currentUserId = UserContext.getCurrentUserId();
            if (currentUserId == null || !currentUserId.equals(itemQueryVO.getSellerId())) {
                throw new BusinessException(ResultCode.ITEM_NOT_FOUND);
            }
        }
        return itemQueryVO;
    }

    /**
     * 编辑商品并重新发布
     * @param userItemEditDTO
     */
    @Override
    public void Resave(UserItemEditDTO userItemEditDTO) {

        Item item = itemMapper.selectById(userItemEditDTO.getId());
        if (item == null) {
            throw new BusinessException(ResultCode.ITEM_NOT_FOUND);
        }
        //判断商品的归属
        if (!item.getSellerId().equals(UserContext.getCurrentUserId())) {
            throw new BusinessException(ResultCode.FORBIDDEN);
        }
        //判断商品状态
        if (!(item.getStatus().equals(ItemStatus.PENDING_AUDIT.name()) || item.getStatus().equals(ItemStatus.REJECTED.name()))) {
            throw new BusinessException(ResultCode.FORBIDDEN);
        }
        //判断商品的出售模式
        SaleMode saleMode = SaleMode.fromCode(item.getSaleMode());
        validateCategory(userItemEditDTO.getCategoryId());
        validateItemFields(saleMode, userItemEditDTO.getTitle(), userItemEditDTO.getFixedPrice(), userItemEditDTO.getStock(),
                userItemEditDTO.getStartPrice(), userItemEditDTO.getBidIncrement(), userItemEditDTO.getDepositAmount(), userItemEditDTO.getAuctionDurationMinutes());
        LambdaUpdateWrapper<Item> updateWrapper = new LambdaUpdateWrapper<>();
        if (saleMode == SaleMode.FIXED_PRICE) {
            updateWrapper.set(Item::getTitle, userItemEditDTO.getTitle())
                    .set(Item::getCategoryId, userItemEditDTO.getCategoryId())
                    .set(Item::getDescription, userItemEditDTO.getDescription())
                    .set(Item::getCoverImageUrl, userItemEditDTO.getCoverImageUrl())
                    .set(Item::getFixedPrice, userItemEditDTO.getFixedPrice())
                    .set(Item::getStock, userItemEditDTO.getStock())
                    .set(Item::getStatus, ItemStatus.PENDING_AUDIT.name())
                    .set(Item::getAuditorId, null)
                    .set(Item::getAuditRemark, null)
                    .eq(Item::getId, userItemEditDTO.getId())
                    .in(Item::getStatus, List.of(ItemStatus.PENDING_AUDIT.name(), ItemStatus.REJECTED.name()));
            int rows = itemMapper.update(null, updateWrapper);
            if (rows == 0)
                throw new BusinessException(ResultCode.ITEM_STATUS_INVALID);
        }else if (saleMode == SaleMode.AUCTION) {
            updateWrapper.set(Item::getTitle, userItemEditDTO.getTitle())
                    .set(Item::getCategoryId, userItemEditDTO.getCategoryId())
                    .set(Item::getDescription, userItemEditDTO.getDescription())
                    .set(Item::getCoverImageUrl, userItemEditDTO.getCoverImageUrl())
                    .set(Item::getStartPrice, userItemEditDTO.getStartPrice())
                    .set(Item::getBidIncrement, userItemEditDTO.getBidIncrement())
                    .set(Item::getDepositAmount, userItemEditDTO.getDepositAmount())
                    .set(Item::getAuctionDurationMinutes, userItemEditDTO.getAuctionDurationMinutes())
                    .set(Item::getStatus, ItemStatus.PENDING_AUDIT.name())
                    .set(Item::getAuditorId, null)
                    .set(Item::getAuditRemark, null)
                    .eq(Item::getId, userItemEditDTO.getId())
                    .in(Item::getStatus, List.of(ItemStatus.PENDING_AUDIT.name(), ItemStatus.REJECTED.name()));
            int rows = itemMapper.update(null, updateWrapper);
            if (rows == 0)
                throw new BusinessException(ResultCode.ITEM_STATUS_INVALID);
        }
        cacheClient.deleteAfterCommit(RedisConstants.CACHE_ITEM_KEY + userItemEditDTO.getId());


    }

    /**
     * @param id
     */
    @Override
    @Transactional
    public void close(Long id) {
        Item item = itemMapper.selectOne(
                new LambdaQueryWrapper<Item>().eq(Item::getId, id).last("FOR UPDATE"));
        if (item == null){
            throw new BusinessException(ResultCode.ITEM_NOT_FOUND);
        }
        Long sellerId = item.getSellerId();
        if (!sellerId.equals(UserContext.getCurrentUserId())) {
            throw new BusinessException(ResultCode.FORBIDDEN);
        }
        LambdaUpdateWrapper<Item> updateWrapper = new LambdaUpdateWrapper<>();
        SaleMode saleMode = SaleMode.fromCode(item.getSaleMode());
        if (saleMode == SaleMode.FIXED_PRICE) {
            if (item.getStatus().equals(ItemStatus.ON_SALE.name())){
                updateWrapper.set(Item::getStatus, ItemStatus.CLOSED.name())
                        .eq(Item::getId, id).eq(Item::getStatus, ItemStatus.ON_SALE.name());
                int rows = itemMapper.update(null, updateWrapper);
                if (rows == 0){
                    throw new BusinessException(ResultCode.ITEM_STATUS_INVALID);
                }
            }else {
                throw new BusinessException(ResultCode.ITEM_STATUS_INVALID);
            }
        }else if (saleMode == SaleMode.AUCTION){
            if (item.getCurrentBidderId() == null){
                updateWrapper.set(Item::getStatus, ItemStatus.CLOSED.name())
                        .eq(Item::getId, id)
                        .eq(Item::getStatus, ItemStatus.AUCTIONING.name())
                        .isNull(Item::getCurrentBidderId);
                int rows = itemMapper.update(null, updateWrapper);
                if (rows == 0){
                    throw new BusinessException(ResultCode.ITEM_STATUS_INVALID);
                }
                TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                    @Override
                    public void afterCommit() {
                        userWalletService.refundItemDepositsAsync(id, null, "商品已关闭退还保证金");
                    }
                });
            }else {
                throw new BusinessException(ResultCode.ITEM_STATUS_INVALID);
            }
        }
        cacheClient.deleteAfterCommit(RedisConstants.CACHE_ITEM_KEY + id);
    }

    /**
     * 分页查询个人商品
     * @param userItemPageQueryDTO
     * @return
     */
    @Override
    public PageResult<UserItemPageQueryVO> myPage(UserItemPageQueryDTO userItemPageQueryDTO) {
        Page<UserItemPageQueryVO> page = new Page<>(userItemPageQueryDTO.getPage(), userItemPageQueryDTO.getPageSize());
        Long sellerId = UserContext.getCurrentUserId();

        itemMapper.myPage(page, sellerId, userItemPageQueryDTO);

        return new PageResult<>(page.getTotal(), page.getRecords());
    }


    /**
     * 校验分类存在且处于启用状态
     */
    private void validateCategory(Long categoryId) {
        if (categoryId == null) {
            throw new BusinessException(ResultCode.BAD_REQUEST, MessageConstants.INVALID_CATEGORY_ID);
        }
        Category category = categoryMapper.selectById(categoryId);
        if (category == null || !Integer.valueOf(StatusConstants.ENABLED).equals(category.getStatus())) {
            throw new BusinessException(ResultCode.CATEGORY_NOT_FOUND);
        }
    }

    /**
     * 校验商品发布/编辑的通用字段（按交易模式分别校验）
     */
    private static void validateItemFields(SaleMode saleMode,
                                           String title,
                                           BigDecimal fixedPrice,
                                           Integer stock,
                                           BigDecimal startPrice,
                                           BigDecimal bidIncrement,
                                           BigDecimal depositAmount,
                                           Integer auctionDurationMinutes) {
        if (!StringUtils.hasText(title)) {
            throw new BusinessException(ResultCode.BAD_REQUEST, MessageConstants.INVALID_TITLE);
        }
        if (saleMode == null) {
            throw new BusinessException(ResultCode.BAD_REQUEST, MessageConstants.INVALID_SALE_MODE);
        }
        if (saleMode == SaleMode.FIXED_PRICE) {
            if (fixedPrice == null || fixedPrice.compareTo(BigDecimal.ZERO) <= 0) {
                throw new BusinessException(ResultCode.BAD_REQUEST, MessageConstants.INVALID_FIXED_PRICE);
            }
            if (stock == null || stock <= 0) {
                throw new BusinessException(ResultCode.BAD_REQUEST, MessageConstants.INVALID_STOCK);
            }
        } else if (saleMode == SaleMode.AUCTION) {
            if (startPrice == null || startPrice.compareTo(BigDecimal.ZERO) <= 0) {
                throw new BusinessException(ResultCode.BAD_REQUEST, MessageConstants.INVALID_START_AUCTION_PRICE);
            }
            if (bidIncrement == null || bidIncrement.compareTo(BigDecimal.ZERO) <= 0) {
                throw new BusinessException(ResultCode.BAD_REQUEST, MessageConstants.INVALID_BID_INCREMENT);
            }
            if (depositAmount == null
                    || depositAmount.compareTo(BigDecimal.ZERO) <= 0
                    || depositAmount.compareTo(startPrice) > 0) {
                throw new BusinessException(ResultCode.BAD_REQUEST, MessageConstants.INVALID_DEPOSIT_AMOUNT);
            }
            if (auctionDurationMinutes == null || auctionDurationMinutes < 10 || auctionDurationMinutes > 10080) {
                throw new BusinessException(ResultCode.BAD_REQUEST, MessageConstants.INVALID_AUCTION_DURATION_TIME);
            }
        }
    }



}
