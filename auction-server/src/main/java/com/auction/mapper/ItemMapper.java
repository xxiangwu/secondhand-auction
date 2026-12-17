package com.auction.mapper;

import com.auction.dto.AdminItemPageQueryDTO;
import com.auction.entity.Item;
import com.auction.vo.AdminItemVO;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import org.apache.ibatis.annotations.Param;

public interface ItemMapper extends BaseMapper<Item> {


    Page<AdminItemVO> adminItemPage(Page<AdminItemVO> page, @Param("adminItemPageQueryDTO") AdminItemPageQueryDTO adminItemPageQueryDTO);

    AdminItemVO getAuditItem(Long id);
}
