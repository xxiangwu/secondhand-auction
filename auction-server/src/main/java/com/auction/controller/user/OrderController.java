package com.auction.controller.user;


import com.auction.annotation.RequireRole;
import com.auction.dto.OrderActionDTO;
import com.auction.enumeration.UserRole;
import com.auction.result.Result;
import com.auction.service.UserOrderService;
import com.auction.vo.OrderCreateVO;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "订单交易接口")
@RestController("userOrderController")
@RequestMapping("/user/order")
@RequireRole(UserRole.USER)
public class OrderController {

    @Autowired
    private UserOrderService userOrderService;


    /**
     * 一口价下单
     */
    @PostMapping("/fixed-price/{itemId}")
    public Result<OrderCreateVO> createFixedPriceOrder(
            @PathVariable Long itemId,
            @RequestBody(required = false) OrderActionDTO orderCreateDTO) {
        return Result.success(userOrderService.createFixedPriceOrder(itemId, orderCreateDTO));
    }


    /**
     * 买家支付订单
     */
    @PutMapping("/{orderNo}/pay")
    public Result<String> payOrder(@PathVariable String orderNo,@RequestBody(required = false) OrderActionDTO orderCreateDTO) {
        userOrderService.payOrder(orderNo, orderCreateDTO);
        return Result.success();
    }


    /**
     * 取消待支付订单
     */
    @PutMapping("/{orderNo}/cancel")
    public Result<String> cancelOrder(@PathVariable String orderNo, @RequestBody(required = false) OrderActionDTO orderActionDTO) {
        userOrderService.cancelOrder(orderNo, orderActionDTO);
        return Result.success();
    }

    /**
     * 卖家发货
     */
    @PutMapping("/{orderNo}/ship")
    @RequireRole(UserRole.USER)
    public Result<String> shipOrder(@PathVariable String orderNo, @RequestBody(required = false) OrderActionDTO orderActionDTO) {
        userOrderService.shipOrder(orderNo, orderActionDTO);
        return Result.success();
    }







}
