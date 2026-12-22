package com.auction.mapper;

import com.auction.dto.AdminItemPageQueryDTO;
import com.auction.dto.ItemPageQueryDTO;
import com.auction.dto.UserItemPageQueryDTO;
import com.auction.entity.Item;
import com.auction.vo.AdminItemVO;
import com.auction.vo.ItemPageQueryVO;
import com.auction.vo.UserItemPageQueryVO;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Update;

public interface ItemMapper extends BaseMapper<Item> {


    ItemPageQueryVO getById(Long id);

    Page<AdminItemVO> adminItemPage(Page<AdminItemVO> page, @Param("adminItemPageQueryDTO") AdminItemPageQueryDTO adminItemPageQueryDTO);

    AdminItemVO getAuditItem(Long id);

    Page<ItemPageQueryVO> itemPageQuery(Page<ItemPageQueryVO> page, @Param("itemPageQueryDTO") ItemPageQueryDTO itemPageQueryDTO);

    Page<UserItemPageQueryVO> myPage(Page<UserItemPageQueryVO> page, @Param("sellerId") Long sellerId, @Param("userItemPageQueryDTO") UserItemPageQueryDTO userItemPageQueryDTO);

    //原子扣库存
    @Update("UPDATE item " +
            "SET status = IF(stock = 1, 'SOLD', status), " +
            "    stock = stock - 1 " +
            "WHERE id = #{itemId} AND status = 'ON_SALE' AND stock > 0 AND deleted = 0")
    int deductStock(@Param("itemId") Long itemId);

    //恢复库存
    @Update("UPDATE item " +
            "SET stock = stock + 1, " +
            "    status = IF(status = 'SOLD', 'ON_SALE', status) " +
            "WHERE id = #{itemId} AND deleted = 0")
    int restoreStock(@Param("itemId") Long itemId);
}
