package com.auction.service.impl.admin;

import com.auction.constant.StatusConstants;
import com.auction.dto.AdminLoginDTO;
import com.auction.entity.SysUser;
import com.auction.enumeration.ResultCode;
import com.auction.enumeration.UserRole;
import com.auction.exception.BusinessException;
import com.auction.mapper.SysUserMapper;
import com.auction.service.AuthService;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

@Service
public class AuthServiceImpl implements AuthService {
    @Autowired
    private SysUserMapper sysUserMapper;

    @Autowired
    private PasswordEncoder passwordEncoder;

    /**
     * 管理端登录
     * @param adminLoginDTO
     * @return
     */
    @Override
    public SysUser login(AdminLoginDTO adminLoginDTO) {
        String username = adminLoginDTO.getUsername();
        String password = adminLoginDTO.getPassword();
        SysUser sysUser = sysUserMapper.selectOne(new LambdaQueryWrapper<SysUser>().eq(SysUser::getUsername, username));

        // 用户不存在或密码错误
        if (sysUser == null || password == null || !passwordEncoder.matches(password, sysUser.getPasswordHash())) {
            throw new BusinessException(ResultCode.INVALID_CREDENTIALS);
        }
        // 用户禁用
        if (Integer.valueOf(StatusConstants.DISABLED).equals(sysUser.getStatus())) {
            throw new BusinessException(ResultCode.USER_DISABLED);
        }
        //检验身份是否合法
        if (!UserRole.ADMIN.name().equals(sysUser.getRole())) {
            throw new BusinessException(ResultCode.FORBIDDEN);
        }

        return sysUser;
    }
}
