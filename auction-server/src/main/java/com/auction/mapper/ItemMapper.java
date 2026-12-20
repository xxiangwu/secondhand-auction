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

public interface ItemMapper extends BaseMapper<Item> {


    ItemPageQueryVO getById(Long id);

    Page<AdminItemVO> adminItemPage(Page<AdminItemVO> page, @Param("adminItemPageQueryDTO") AdminItemPageQueryDTO adminItemPageQueryDTO);

    AdminItemVO getAuditItem(Long id);

    Page<ItemPageQueryVO> itemPageQuery(Page<ItemPageQueryVO> page, @Param("itemPageQueryDTO") ItemPageQueryDTO itemPageQueryDTO);

    Page<UserItemPageQueryVO> myPage(Page<UserItemPageQueryVO> page, @Param("sellerId") Long sellerId, @Param("userItemPageQueryDTO") UserItemPageQueryDTO userItemPageQueryDTO);
}
