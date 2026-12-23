package com.auction.mapper;

import com.auction.dto.OrderPageQueryDTO;
import com.auction.dto.UserOrderPageQueryDTO;
import com.auction.entity.TradeOrder;
import com.auction.vo.OrderVO;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public interface TradeOrderMapper extends BaseMapper<TradeOrder> {
    Page<OrderVO> page(Page<OrderVO> page, @Param("orderPageQueryDTO") OrderPageQueryDTO orderPageQueryDTO);

    OrderVO getByOrderNo(String orderNo);


    @Select("SELECT COALESCE(SUM(total_amount), 0) FROM trade_order " +
            "WHERE status IN ('PAID', 'SHIPPED', 'COMPLETED') " +
            "AND pay_time >= #{todayStart} AND pay_time < #{tomorrowStart}")
    BigDecimal sumTurnover(@Param("todayStart") LocalDateTime todayStart, @Param("tomorrowStart") LocalDateTime tomorrowStart);

    Page<OrderVO> userPage(Page<OrderVO> page, @Param("userId") Long userId, @Param("userOrderPageQueryDTO") UserOrderPageQueryDTO userOrderPageQueryDTO);
}
