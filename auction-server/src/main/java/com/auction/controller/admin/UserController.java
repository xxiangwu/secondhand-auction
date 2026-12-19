package com.auction.controller.admin;

import com.auction.annotation.AuditLog;
import com.auction.annotation.RequireRole;
import com.auction.constant.ActionConstants;
import com.auction.dto.UserDTO;
import com.auction.dto.UserPageQueryDTO;
import com.auction.enumeration.LogModule;
import com.auction.enumeration.UserRole;
import com.auction.result.PageResult;
import com.auction.result.Result;
import com.auction.service.AdminUserService;
import com.auction.vo.AdminUserDetailsVO;
import com.auction.vo.UserPageQueryVO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "管理端-平台账号管理接口")
@RestController
@RequestMapping("/admin/user")
@RequireRole(UserRole.ADMIN)
public class UserController {

    @Autowired
    private AdminUserService adminUserService;

    /**
     * 分页查询平台账号
     */
    @Operation(summary = "分页查询平台账号")
    @GetMapping("/page")
    public Result<PageResult<UserPageQueryVO>> page(UserPageQueryDTO userPageQueryDTO) {
        PageResult<UserPageQueryVO> pageResult = adminUserService.page(userPageQueryDTO);
        return Result.success(pageResult);
    }

    /**
     * 根据id查询账号详情，脱敏，不返回密码
     */
    @Operation(summary = "根据id查询账号详情")
    @GetMapping("/{id}")
    public Result<AdminUserDetailsVO> getById(@PathVariable Long id){
        AdminUserDetailsVO adminUserDetailsVO = adminUserService.getById(id);
        return Result.success(adminUserDetailsVO);
    }

    /**
     * 新增管理员账号
     */
    @Operation(summary = "新增管理员账号")
    @AuditLog(value = LogModule.USER_ADD,action = ActionConstants.ADD_ADMIN_USER)
    @PostMapping("/admin")
    public Result<Long> addAdminUser(@Valid @RequestBody UserDTO adminUserDTO) {
        Long id = adminUserService.addAdminUser(adminUserDTO);
        return Result.success(id);
    }

    /**
     * 启用禁用账号
     */
    @Operation(summary = "启用禁用账号")
    @PutMapping("/status/{status}")
    @AuditLog(value = LogModule.USER_START_OR_STOP,action = ActionConstants.START_OR_STOP_USER)
    public Result<String> startOrStop(@PathVariable Integer status, Long id) {
        adminUserService.startOrStop(status,id);
        return Result.success();
    }


}
