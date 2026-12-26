package com.auction.service.impl.user;

import com.auction.constant.MessageConstants;
import com.auction.constant.StatusConstants;
import com.auction.context.UserContext;
import com.auction.dto.UserDTO;
import com.auction.dto.UserLoginDTO;
import com.auction.dto.UserPasswordDTO;
import com.auction.dto.UserUpdateDTO;
import com.auction.entity.SysUser;
import com.auction.entity.UserWallet;
import com.auction.enumeration.ResultCode;
import com.auction.enumeration.UserRole;
import com.auction.exception.BusinessException;
import com.auction.mapper.SysUserMapper;
import com.auction.mapper.UserWalletMapper;
import com.auction.service.impl.TokenService;
import com.auction.service.UserService;
import com.auction.vo.UserProfileVO;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import org.springframework.beans.BeanUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;

@Service
public class UserServiceImpl implements UserService {
    @Autowired
    private SysUserMapper sysUserMapper;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private UserWalletMapper userWalletMapper;

    @Autowired
    private TokenService tokenService;


    /**
     * 用户注册
     * @param userDTO
     */
    @Override
    @Transactional
    public Long save(UserDTO userDTO) {
        if (!StringUtils.hasText(userDTO.getPassword())) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "密码不能为空");
        }
        //判断用户是否存在
        if (sysUserMapper.exists(new LambdaQueryWrapper<SysUser>().eq(SysUser::getUsername, userDTO.getUsername()).or().eq(SysUser::getPhone, userDTO.getPhone()))) {
            throw new BusinessException(ResultCode.USER_ALREADY_EXISTS, MessageConstants.USER_ALREADY_EXISTS);
        }
        SysUser sysUser = SysUser.builder()
                .username(userDTO.getUsername())
                .passwordHash(passwordEncoder.encode(userDTO.getPassword()))
                .status(StatusConstants.ENABLED)
                .nickname(userDTO.getNickname())
                .phone(userDTO.getPhone())
                .role(UserRole.USER.name())
                .build();
        sysUserMapper.insert(sysUser);
        //初始化钱包
        UserWallet wallet = UserWallet.builder()
                .userId(sysUser.getId())
                .availableBalance(BigDecimal.ZERO)
                .frozenBalance(BigDecimal.ZERO)
                .build();
        userWalletMapper.insert(wallet);
        return sysUser.getId();

    }

    /**
     * 用户登录
     * @param userLoginDTO
     * @return
     */
    @Override
    public SysUser login(UserLoginDTO userLoginDTO) {

        SysUser sysUser = sysUserMapper.selectOne(new LambdaQueryWrapper<SysUser>().eq(SysUser::getUsername, userLoginDTO.getUsername()));

        // 用户不存在或密码错误
        if (sysUser == null || userLoginDTO.getPassword() == null || !passwordEncoder.matches(userLoginDTO.getPassword(), sysUser.getPasswordHash())) {
            throw new BusinessException(ResultCode.INVALID_CREDENTIALS);
        }
        // 用户禁用
        if (Integer.valueOf(StatusConstants.DISABLED).equals(sysUser.getStatus())) {
            throw new BusinessException(ResultCode.USER_DISABLED);
        }
        //检验身份是否合法
        if (!UserRole.USER.name().equals(sysUser.getRole())) {
            throw new BusinessException(ResultCode.FORBIDDEN);
        }

        return sysUser;
    }

    /**
     * 获取用户信息
     * @return
     */
    @Override
    public UserProfileVO getProfile() {
        Long id = UserContext.getCurrentUserId();
        SysUser sysUser = sysUserMapper.selectById(id);
        if (sysUser == null){
            throw new BusinessException(ResultCode.NOT_FOUND, MessageConstants.USER_NOT_EXIST);
        }
        UserProfileVO userProfileVO = new UserProfileVO();
        BeanUtils.copyProperties(sysUser, userProfileVO);

        return userProfileVO;
    }

    /**
     * 修改用户信息
     * @param userUpdateDTO
     */
    @Override
    public void updateProfile(UserUpdateDTO userUpdateDTO) {
        Long id = UserContext.getCurrentUserId();
        SysUser sysUser = sysUserMapper.selectById(id);
        if (sysUser == null){
            throw new BusinessException(ResultCode.NOT_FOUND, MessageConstants.USER_NOT_EXIST);
        }
        if (sysUserMapper.exists(new LambdaQueryWrapper<SysUser>()
                .eq(SysUser::getPhone, userUpdateDTO.getPhone())
                .ne(SysUser::getId, id))) {
            throw new BusinessException(ResultCode.USER_ALREADY_EXISTS, MessageConstants.PHONE_ALREADY_EXISTS);
        }
        sysUserMapper.update(null, new LambdaUpdateWrapper<SysUser>().eq(SysUser::getId, id)
                .set(SysUser::getNickname, userUpdateDTO.getNickname())
                .set(SysUser::getPhone, userUpdateDTO.getPhone())
                .set(StringUtils.hasText(userUpdateDTO.getAvatarUrl()), SysUser::getAvatarUrl, userUpdateDTO.getAvatarUrl()));
    }

    /**
     *
     */
    @Override
    public void updatePassword(UserPasswordDTO userPasswordDTO) {
        Long id = UserContext.getCurrentUserId();
        SysUser sysUser = sysUserMapper.selectById(id);
        if (sysUser == null){
            throw new BusinessException(ResultCode.NOT_FOUND, MessageConstants.USER_NOT_EXIST);
        }
        if (!passwordEncoder.matches(userPasswordDTO.getOldPassword(), sysUser.getPasswordHash())) {
            throw new BusinessException(ResultCode.INVALID_CREDENTIALS, MessageConstants.OLD_PASSWORD_ERROR);
        }
        sysUserMapper.update(null, new LambdaUpdateWrapper<SysUser>().eq(SysUser::getId, id)
                .set(SysUser::getPasswordHash, passwordEncoder.encode(userPasswordDTO.getNewPassword())));

        tokenService.kickOutUser(id);

    }
}
