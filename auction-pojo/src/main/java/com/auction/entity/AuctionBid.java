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
@TableName("auction_bid")
public class AuctionBid implements Serializable {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long itemId;
    private Long bidderId;
    private BigDecimal bidAmount;

    /** 是否触发结拍前60秒延时：0-否，1-是 */
    private Integer triggeredExtension;

    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createTime;
}
