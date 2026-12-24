package com.auction.service.impl.admin;

import com.auction.constant.DefaultPasswordConstants;
import com.auction.constant.MessageConstants;
import com.auction.constant.StatusConstants;
import com.auction.context.UserContext;
import com.auction.dto.UserDTO;
import com.auction.dto.UserPageQueryDTO;
import com.auction.entity.SysUser;
import com.auction.enumeration.ResultCode;
import com.auction.enumeration.UserRole;
import com.auction.exception.BusinessException;
import com.auction.mapper.SysUserMapper;
import com.auction.result.PageResult;
import com.auction.service.AdminUserService;
import com.auction.service.impl.TokenService;
import com.auction.vo.AdminUserDetailsVO;
import com.auction.vo.UserPageQueryVO;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import org.springframework.beans.BeanUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

@Service
public class AdminUserServiceImpl implements AdminUserService {

    @Autowired
    private SysUserMapper sysUserMapper;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private TokenService tokenService;

    /**
     * 分页查询平台账号
     * @param userPageQueryDTO
     * @return
     */
    @Override
    public PageResult<UserPageQueryVO> page(UserPageQueryDTO userPageQueryDTO) {

        Page<UserPageQueryVO> page = new Page<>(userPageQueryDTO.getPage(), userPageQueryDTO.getPageSize());
        sysUserMapper.userPageQuery(page, userPageQueryDTO);
        return new PageResult<>(page.getTotal(), page.getRecords());
    }

    /**
     * 根据id获取平台账号详细信息
     * @param id
     * @return
     */
    @Override
    public AdminUserDetailsVO getById(Long id) {
        SysUser sysUser = sysUserMapper.selectById(id);
        if (sysUser == null){
            throw new BusinessException(ResultCode.NOT_FOUND,MessageConstants.USER_NOT_EXIST);
        }
        AdminUserDetailsVO adminUserDetailsVO = new AdminUserDetailsVO();
        BeanUtils.copyProperties(sysUser, adminUserDetailsVO);
        return adminUserDetailsVO;
    }

    /**
     * @param adminUserDTO
     * @return
     */
    @Override
    public Long addAdminUser(UserDTO adminUserDTO) {
        //判断用户是否存在
        String username = adminUserDTO.getUsername();
        String phone = adminUserDTO.getPhone();
        if (sysUserMapper.exists(new LambdaQueryWrapper<SysUser>().eq(SysUser::getUsername, username).or().eq(SysUser::getPhone, phone))) {
            throw new BusinessException(ResultCode.USER_ALREADY_EXISTS, MessageConstants.USER_ALREADY_EXISTS);
        }
        //新建用户
        String password = StringUtils.hasText(adminUserDTO.getPassword()) ? adminUserDTO.getPassword() : DefaultPasswordConstants.DEFAULT_PASSWORD;
        SysUser sysUser = SysUser.builder()
                .username(username)
                .passwordHash(passwordEncoder.encode(password))
                .status(StatusConstants.ENABLED)
                .nickname(adminUserDTO.getNickname())
                .phone(adminUserDTO.getPhone())
                .role(UserRole.ADMIN.name())
                .build();
        sysUserMapper.insert(sysUser);
        return sysUser.getId();
    }

    /**
     * 启用禁用账号
     * @param status
     * @param id
     */
    @Override
    public void startOrStop(Integer status, Long id) {
        if (id == null) {
            throw new BusinessException(ResultCode.BAD_REQUEST, MessageConstants.INVALID_USER_ID);
        }
        if (status == null || (status != StatusConstants.ENABLED && status != StatusConstants.DISABLED)) {
            throw new BusinessException(ResultCode.BAD_REQUEST, MessageConstants.INVALID_USER_STATUS);
        }
        if (status == StatusConstants.DISABLED && id.equals(UserContext.getCurrentUserId())) {
            throw new BusinessException(ResultCode.BAD_REQUEST, MessageConstants.CANNOT_DISABLE_CURRENT_ADMIN);
        }
        SysUser sysUser = SysUser.builder()
                .status(status)
                .id(id)
                .build();
        int rows = sysUserMapper.updateById(sysUser);
        if (rows == 0) {
            throw new BusinessException(ResultCode.NOT_FOUND, MessageConstants.USER_NOT_EXIST);
        }
        if (status == StatusConstants.DISABLED) {
            //禁用账号，删除该账号的登录态
            tokenService.kickOutUser(id);
        }

    }
}
