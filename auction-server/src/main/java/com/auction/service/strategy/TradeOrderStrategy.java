package com.auction.service.strategy;

import com.auction.entity.Item;
import com.auction.entity.TradeOrder;
import com.auction.enumeration.SaleMode;

/**
 * 交易下单策略接口（策略模式骨架）。
 * <p>
 * 后续实现两个核心策略 Bean，并通过 Map<SaleMode, TradeOrderStrategy> 按模式自动路由，消除 if-else：
 * 1. FixedPriceOrderStrategy：一口价直卖下单（校验库存 -> 原子扣库存 -> 生成待支付订单）
 * 2. AuctionSettleOrderStrategy：限时竞价结拍转单（校验中标人 -> 抵扣已冻结保证金 -> 生成待付尾款订单）
 */
public interface TradeOrderStrategy {

    /** 返回当前策略支持的交易模式 */
    SaleMode supportedMode();

    /**
     * 按对应模式创建统一交易订单
     *
     * @param item    商品快照
     * @param buyerId 买家/中标人ID
     * @return 生成的统一交易订单
     */
    TradeOrder createOrder(Item item, Long buyerId, String shippingAddress);
}
