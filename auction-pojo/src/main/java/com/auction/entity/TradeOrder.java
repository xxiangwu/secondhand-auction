package com.auction.entity;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;
import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@TableName("trade_order")
public class TradeOrder implements Serializable {

    @TableId(type = IdType.AUTO)
    private Long id;

    private String orderNo;
    private Long itemId;
    private Long sellerId;
    private Long buyerId;

    /** 1-一口价直卖，2-限时竞价中标 */
    private Integer saleMode;

    private BigDecimal totalAmount;
    private BigDecimal depositDeducted;
    private BigDecimal payableAmount;

    /** PENDING_PAY / PAID / SHIPPED / COMPLETED / CANCELLED */
    private String status;

    /** 买家收货信息（轻量选填快照，如“张三 13800138000 北京市海淀区...”） */
    private String shippingAddress;

    /** 卖家发货快递单号（选填） */
    private String trackingNo;

    private LocalDateTime payExpireTime;
    private LocalDateTime payTime;
    private LocalDateTime shipTime;
    private LocalDateTime completeTime;
    private LocalDateTime cancelTime;
    private String cancelReason;

    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createTime;

    @TableField(fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updateTime;
}
