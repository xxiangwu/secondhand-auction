package com.auction.controller.admin;

import com.auction.annotation.AuditLog;
import com.auction.annotation.RequireRole;
import com.auction.constant.ActionConstants;
import com.auction.dto.AdminItemPageQueryDTO;
import com.auction.dto.AuditDTO;
import com.auction.dto.ForceCloseDTO;
import com.auction.enumeration.LogModule;
import com.auction.enumeration.UserRole;
import com.auction.result.PageResult;
import com.auction.result.Result;
import com.auction.service.AuditItemService;
import com.auction.vo.AdminItemVO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "管理端-商品审核与监管接口")
@RequireRole(UserRole.ADMIN)
@RestController
@RequestMapping("/admin/item")
public class AuditController {

    @Autowired
    private  AuditItemService auditItemService;

    /**
     * 分页查询全平台/待审核商品
     */
    @Operation(summary = "分页查询全平台/待审核商品")
    @GetMapping("/page")
    public Result<PageResult<AdminItemVO>> page(AdminItemPageQueryDTO adminItemPageQueryDTO) {

        PageResult<AdminItemVO> pageResult = auditItemService.page(adminItemPageQueryDTO);

        return Result.success(pageResult);
    }

    /**
     * 查询商品审核详情
     */
    @Operation(summary = "查询商品审核详情")
    @GetMapping("/{id}")
    public Result<AdminItemVO> getAuditItem(@PathVariable Long id) {
        AdminItemVO adminItemVO = auditItemService.getAuditItem(id);
        return Result.success(adminItemVO);
    }

    /**
     * 商品审核
     */
    @Operation(summary = "商品审核")
    @PutMapping("/{id}/audit")
    @AuditLog(value = LogModule.ITEM_AUDIT, action = ActionConstants.AUDIT_ITEM)
    public Result<String> audit(@PathVariable Long id, @Valid @RequestBody AuditDTO auditDTO) {
        auditItemService.audit(id, auditDTO);
        return Result.success();
    }

    /**
     * 强制下架商品
     */
    @Operation(summary = "强制下架商品")
    @PutMapping("/{id}/force-close")
    @AuditLog(value = LogModule.ITEM_FORCE_OFFLINE, action = ActionConstants.FORCE_CLOSE_ITEM)
    public Result<String> forceClose(@PathVariable Long id, @Valid @RequestBody ForceCloseDTO forceCloseDTO) {
        auditItemService.forceClose(id, forceCloseDTO);
        return Result.success();
    }


}
