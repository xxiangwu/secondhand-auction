package com.auction.service;

import com.auction.dto.AdminLoginDTO;
import com.auction.entity.SysUser;

public interface AuthService {
    SysUser login(AdminLoginDTO adminLoginDTO);
}
