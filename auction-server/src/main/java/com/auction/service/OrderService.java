package com.auction.service;

import com.auction.dto.OrderPageQueryDTO;
import com.auction.result.PageResult;
import com.auction.vo.OrderVO;

public interface OrderService {
    PageResult<OrderVO> page(OrderPageQueryDTO orderPageQueryDTO);

    OrderVO getByOrderNo(String orderNo);
}
