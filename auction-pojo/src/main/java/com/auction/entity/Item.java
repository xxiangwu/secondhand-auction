package com.auction.entity;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.annotation.Version;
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
@TableName("item")
public class Item implements Serializable {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long sellerId;
    private String title;

    /** 商品分类ID（关联 category.id） */
    private Long categoryId;

    private String description;
    private String coverImageUrl;

    /** 1-一口价直卖，2-限时竞价拍卖 */
    private Integer saleMode;

    /** PENDING_AUDIT / ON_SALE / AUCTIONING / SOLD / UNSOLD / CLOSED / REJECTED */
    private String status;

    // 一口价字段
    private BigDecimal fixedPrice;
    private Integer stock;

    // 限时竞价字段
    private BigDecimal startPrice;
    private BigDecimal bidIncrement;
    private BigDecimal depositAmount;
    private BigDecimal currentBidPrice;
    private Long currentBidderId;
    private Integer bidCount;
    private LocalDateTime auctionStartTime;
    private LocalDateTime auctionEndTime;
    private Integer extendCount;

    // 审核字段（由管理员审核）
    private Long auditorId;
    private String auditRemark;

    @Version
    private Integer version;

    @TableLogic
    private Integer deleted;

    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createTime;

    @TableField(fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updateTime;
}
