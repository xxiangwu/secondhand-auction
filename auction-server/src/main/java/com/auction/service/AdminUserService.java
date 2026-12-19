package com.auction.service;

import com.auction.dto.UserDTO;
import com.auction.dto.UserPageQueryDTO;
import com.auction.result.PageResult;
import com.auction.vo.AdminUserDetailsVO;
import com.auction.vo.UserPageQueryVO;

public interface AdminUserService {
    PageResult<UserPageQueryVO> page(UserPageQueryDTO userPageQueryDTO);

    AdminUserDetailsVO getById(Long id);

    Long addAdminUser(UserDTO adminUserDTO);

    void startOrStop(Integer status, Long id);
}
