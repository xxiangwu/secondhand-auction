package com.auction.service.impl.admin;

import com.auction.dto.OrderPageQueryDTO;
import com.auction.enumeration.ResultCode;
import com.auction.exception.BusinessException;
import com.auction.mapper.TradeOrderMapper;
import com.auction.result.PageResult;
import com.auction.service.OrderService;
import com.auction.vo.OrderVO;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

@Service
public class OrderServiceImpl implements OrderService {

    @Autowired
    private TradeOrderMapper tradeOrderMapper;



    /**
     * @param orderPageQueryDTO
     * @return
     */
    @Override
    public PageResult<OrderVO> page(OrderPageQueryDTO orderPageQueryDTO) {

        Page<OrderVO> page = new Page<>(orderPageQueryDTO.getPage(), orderPageQueryDTO.getPageSize());
        tradeOrderMapper.page(page, orderPageQueryDTO);
        return new PageResult<>(page.getTotal(), page.getRecords());
    }

    /**
     * @param orderNo
     * @return
     */
    @Override
    public OrderVO getByOrderNo(String orderNo) {
        OrderVO orderVO = tradeOrderMapper.getByOrderNo(orderNo);
        if (orderVO == null) {
            throw new BusinessException(ResultCode.ORDER_NOT_FOUND);
        }
        return orderVO;
    }
}
