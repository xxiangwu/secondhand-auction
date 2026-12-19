package com.auction.service;

import com.auction.dto.UserDTO;
import com.auction.dto.UserLoginDTO;
import com.auction.dto.UserPasswordDTO;
import com.auction.dto.UserUpdateDTO;
import com.auction.entity.SysUser;
import com.auction.vo.UserProfileVO;
import jakarta.validation.Valid;

public interface UserService  {
    Long save(UserDTO userDTO);

    SysUser login(UserLoginDTO userLoginDTO);

    UserProfileVO getProfile();

    void updateProfile(@Valid UserUpdateDTO userUpdateDTO);

    void updatePassword(@Valid UserPasswordDTO userPasswordDTO);
}
