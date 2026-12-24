package com.auction.controller.user;


import com.auction.annotation.RequireRole;
import com.auction.context.LoginUser;
import com.auction.context.UserContext;
import com.auction.dto.UserDTO;
import com.auction.dto.UserLoginDTO;
import com.auction.dto.UserPasswordDTO;
import com.auction.dto.UserUpdateDTO;
import com.auction.entity.SysUser;
import com.auction.enumeration.UserRole;
import com.auction.result.Result;
import com.auction.service.impl.TokenService;
import com.auction.service.UserService;
import com.auction.vo.UserLoginVO;
import com.auction.vo.UserProfileVO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "用户认证与个人中心接口")
@RestController("userUserController")
@RequestMapping("/user/user")
public class UserController {

    @Autowired
    private UserService userService;

    @Autowired
    private TokenService tokenService;

    /**
     * 用户注册
     */
    @Operation(summary = "用户注册")
    @PostMapping("/register")
    public Result<Long> register(@Valid@RequestBody UserDTO userDTO){
        return Result.success(userService.save(userDTO));
    }

    /**
     * 用户登录
     */
    @Operation(summary = "用户登录")
    @PostMapping("/login")
    public Result<UserLoginVO> login(@Valid @RequestBody UserLoginDTO userLoginDTO){
        SysUser sysUser = userService.login(userLoginDTO);

        LoginUser loginUser = LoginUser.builder()
                .userId(sysUser.getId())
                .username(sysUser.getUsername())
                .role(UserRole.valueOf(sysUser.getRole()))
                .build();
        //生成令牌
        String token = tokenService.createToken(loginUser);

        UserLoginVO userLoginVO = UserLoginVO.builder()
                .userId(sysUser.getId())
                .username(sysUser.getUsername())
                .nickname(sysUser.getNickname())
                .avatarUrl(sysUser.getAvatarUrl())
                .role(sysUser.getRole())
                .token(token)
                .build();

        return Result.success(userLoginVO);
    }

    /**
     * 用户退出登录
     */
    @Operation(summary = "用户退出登录")
    @PostMapping("/logout")
    @RequireRole(UserRole.USER)
    public Result<String> logout(HttpServletRequest request) {
        String token = tokenService.extractToken(request);
        tokenService.removeToken(token, UserContext.getCurrentUserId());

        return Result.success();
    }

    /**
     * 用户获取个人信息
     */
    @Operation(summary = "用户获取个人信息")
    @GetMapping("/profile")
    @RequireRole(UserRole.USER)
    public Result<UserProfileVO> getProfile(){

        UserProfileVO userProfileVO = userService.getProfile();
        return Result.success(userProfileVO);
    }

    /**
     * 用户修改个人信息
     */
    @Operation(summary = "用户修改个人信息")
    @PutMapping("/profile")
    @RequireRole(UserRole.USER)
    public Result<String> update(@Valid @RequestBody UserUpdateDTO userUpdateDTO){

        userService.updateProfile(userUpdateDTO);
        return Result.success();
    }

    /**
     * 用户修改密码
     */
    @Operation(summary = "用户修改密码")
    @PutMapping("/password")
    @RequireRole(UserRole.USER)
    public Result<String> updatePassword(@Valid @RequestBody UserPasswordDTO userPasswordDTO){
        userService.updatePassword(userPasswordDTO);
        return Result.success();
    }


}
