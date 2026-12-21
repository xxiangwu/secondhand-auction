package com.auction.controller.admin;


import com.auction.annotation.RequireRole;
import com.auction.dto.OrderPageQueryDTO;
import com.auction.enumeration.UserRole;
import com.auction.result.PageResult;
import com.auction.result.Result;
import com.auction.service.OrderService;
import com.auction.vo.OrderVO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "全平台订单监管")
@RestController
@RequestMapping("/admin/order")
@RequireRole(UserRole.ADMIN)
public class OrderController {

    @Autowired
    private OrderService orderService;


    /**
     * 多条件查询全平台订单
     */
    @Operation(summary = "多条件查询全平台订单")
    @GetMapping("/page")
    public Result<PageResult<OrderVO>> page(OrderPageQueryDTO orderPageQueryDTO){

        PageResult<OrderVO> pageResult = orderService.page(orderPageQueryDTO);
        return Result.success(pageResult);

    }

    /**
     * 查询全平台订单详情
     */
    @Operation(summary = "查询全平台订单详情")
    @GetMapping("/{orderNo}")
    public Result<OrderVO> get(@PathVariable String orderNo){

        OrderVO orderVO = orderService.getByOrderNo(orderNo);
        return Result.success(orderVO);
    }





}
