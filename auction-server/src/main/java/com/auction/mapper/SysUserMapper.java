package com.auction.mapper;

import com.auction.dto.UserPageQueryDTO;
import com.auction.entity.SysUser;
import com.auction.vo.UserPageQueryVO;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import org.apache.ibatis.annotations.Param;


public interface SysUserMapper extends BaseMapper<SysUser> {


    Page<UserPageQueryVO> userPageQuery(Page<UserPageQueryVO> page, @Param("userPageQueryDTO") UserPageQueryDTO userPageQueryDTO);
}
