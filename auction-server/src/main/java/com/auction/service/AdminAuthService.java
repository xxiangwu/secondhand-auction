package com.auction.service;

import com.auction.dto.AdminLoginDTO;
import com.auction.entity.SysUser;

public interface AdminAuthService {
    SysUser login(AdminLoginDTO adminLoginDTO);
}
