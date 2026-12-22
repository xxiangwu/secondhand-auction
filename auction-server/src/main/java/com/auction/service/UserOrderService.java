package com.auction.service;

import com.auction.dto.OrderActionDTO;
import com.auction.entity.TradeOrder;
import com.auction.vo.OrderCreateVO;

public interface UserOrderService {
    OrderCreateVO createFixedPriceOrder(Long itemId, OrderActionDTO orderCreateDTO);

    void payOrder(String orderNo, OrderActionDTO orderActionDTO);

    void cancelOrder(String orderNo, OrderActionDTO orderActionDTO);

    boolean cancelPendingOrder(TradeOrder order, String reason);

    void shipOrder(String orderNo, OrderActionDTO orderActionDTO);
}
