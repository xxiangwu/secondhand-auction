package com.auction.service;

import com.auction.dto.OrderActionDTO;
import com.auction.dto.UserOrderPageQueryDTO;
import com.auction.entity.TradeOrder;
import com.auction.result.PageResult;
import com.auction.vo.OrderCreateVO;
import com.auction.vo.OrderVO;

public interface UserOrderService {
    OrderCreateVO createFixedPriceOrder(Long itemId, OrderActionDTO orderCreateDTO);

    void payOrder(String orderNo, OrderActionDTO orderActionDTO);

    void cancelOrder(String orderNo, OrderActionDTO orderActionDTO);

    boolean cancelPendingOrder(TradeOrder order, String reason);

    void shipOrder(String orderNo, OrderActionDTO orderActionDTO);

    void confirmOrder(String orderNo);

    boolean completeShippedOrder(TradeOrder order);
    boolean cancelUnshippedOrder(TradeOrder order);

    void settleAuctionItem(Long itemId);

    PageResult<OrderVO> pageOrder(UserOrderPageQueryDTO userOrderPageQueryDTO);

    OrderVO getByOrderNo(String orderNo);
}
