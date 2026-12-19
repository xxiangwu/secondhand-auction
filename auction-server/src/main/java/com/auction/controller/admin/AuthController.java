package com.auction.controller.admin;

import com.auction.annotation.RequireRole;
import com.auction.context.LoginUser;
import com.auction.dto.AdminLoginDTO;
import com.auction.entity.SysUser;
import com.auction.enumeration.UserRole;
import com.auction.result.Result;
import com.auction.service.AuthService;
import com.auction.utils.JwtUtil;
import com.auction.vo.AdminLoginVO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 管理端-后台认证与鉴权接口（后续可在此补齐 /admin/auth/login 与 /admin/auth/logout）
 */
@Tag(name = "管理端-后台认证接口")
@RestController
@RequestMapping("/admin/auth")
public class AuthController {

    @Autowired
    private AuthService authService;
    @Autowired
    private JwtUtil jwtUtil;

    @Operation(summary = "管理员登录")
    @PostMapping("/login")
    public Result<AdminLoginVO> login(@Valid @RequestBody AdminLoginDTO adminLoginDTO) {
        SysUser sysUser = authService.login(adminLoginDTO);

        LoginUser loginUser = LoginUser.builder()
                .userId(sysUser.getId())
                .username(sysUser.getUsername())
                .role(UserRole.valueOf(sysUser.getRole()))
                .build();
        //生成jwt令牌
        String token = jwtUtil.generateToken(loginUser);

        AdminLoginVO adminLoginVO = AdminLoginVO.builder()
                .userId(sysUser.getId())
                .username(sysUser.getUsername())
                .nickname(sysUser.getNickname())
                .role(sysUser.getRole())
                .token(token)
                .build();

        return Result.success(adminLoginVO);
    }

    /**
     * 管理端退出登录
     */
    @Operation(summary = "管理员退出登录")
    @RequireRole(UserRole.ADMIN)
    @PostMapping("/logout")
    public Result<String> logout() {
        return Result.success();
    }
}
