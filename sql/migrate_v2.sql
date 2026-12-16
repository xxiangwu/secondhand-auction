-- ============================================================
-- 数据库升级脚本（v1 -> v2）
-- 1. 新增独立商品分类表 category 并初始化默认分类
-- 2. item 表将 category 改为 category_id（保留原测试数据分类映射）
-- 3. trade_order 表新增轻量可选字段 shipping_address、tracking_no
-- 4. 全部表的时间字段统一从 *_at 改为 *_time（create_time / update_time 等）
-- ============================================================

USE secondhand_auction;

-- 1. 新增商品分类表
CREATE TABLE IF NOT EXISTS `category` (
  `id` bigint NOT NULL AUTO_INCREMENT COMMENT '分类ID',
  `name` varchar(32) NOT NULL COMMENT '分类名称（唯一）',
  `sort` int NOT NULL DEFAULT '0' COMMENT '排序（升序）',
  `status` tinyint NOT NULL DEFAULT '1' COMMENT '状态：1-启用，0-禁用',
  `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `update_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_category_name` (`name`),
  KEY `idx_status_sort` (`status`, `sort`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='二手商品分类表';

INSERT IGNORE INTO `category` (`id`, `name`, `sort`, `status`) VALUES
(1, '数码相机', 1, 1),
(2, '游戏机', 2, 1),
(3, '手机电脑', 3, 1),
(4, '户外装备', 4, 1),
(5, '潮玩手办', 5, 1),
(6, '闲置图书', 6, 1);

-- 2. sys_user 时间字段改名
ALTER TABLE `sys_user`
  CHANGE COLUMN `created_at` `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  CHANGE COLUMN `updated_at` `update_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间';

-- 3. user_wallet 时间字段改名
ALTER TABLE `user_wallet`
  CHANGE COLUMN `created_at` `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  CHANGE COLUMN `updated_at` `update_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间';

-- 4. wallet_ledger 时间字段改名
ALTER TABLE `wallet_ledger`
  CHANGE COLUMN `created_at` `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '记账时间';

-- 5. item 迁移 category -> category_id，并修改时间字段名
ALTER TABLE `item`
  ADD COLUMN `category_id` bigint NULL COMMENT '商品分类ID（关联 category.id）' AFTER `title`;

UPDATE `item` i
LEFT JOIN `category` c ON i.category = c.name
SET i.category_id = COALESCE(c.id, 1);

ALTER TABLE `item`
  MODIFY COLUMN `category_id` bigint NOT NULL COMMENT '商品分类ID（关联 category.id）',
  DROP COLUMN `category`,
  CHANGE COLUMN `created_at` `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  CHANGE COLUMN `updated_at` `update_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  ADD KEY `idx_category_status` (`category_id`, `status`);

-- 6. auction_deposit 时间字段改名
ALTER TABLE `auction_deposit`
  CHANGE COLUMN `refunded_at` `refund_time` datetime DEFAULT NULL COMMENT '退还时间',
  CHANGE COLUMN `created_at` `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '缴纳时间',
  CHANGE COLUMN `updated_at` `update_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间';

-- 7. auction_bid 时间字段改名
ALTER TABLE `auction_bid`
  CHANGE COLUMN `created_at` `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '出价时间';

-- 8. trade_order 增加轻量收货地址与快递单号，时间字段统一改名
ALTER TABLE `trade_order`
  ADD COLUMN `shipping_address` varchar(255) DEFAULT NULL COMMENT '买家收货信息（选填快照）' AFTER `status`,
  ADD COLUMN `tracking_no` varchar(64) DEFAULT NULL COMMENT '卖家发货快递单号（选填）' AFTER `shipping_address`,
  CHANGE COLUMN `paid_at` `pay_time` datetime DEFAULT NULL COMMENT '支付完成时间',
  CHANGE COLUMN `shipped_at` `ship_time` datetime DEFAULT NULL COMMENT '卖家发货时间',
  CHANGE COLUMN `completed_at` `complete_time` datetime DEFAULT NULL COMMENT '确认收货完成时间',
  CHANGE COLUMN `cancelled_at` `cancel_time` datetime DEFAULT NULL COMMENT '取消时间',
  CHANGE COLUMN `created_at` `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '下单时间',
  CHANGE COLUMN `updated_at` `update_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间';

-- 9. operation_log 时间字段改名
ALTER TABLE `operation_log`
  CHANGE COLUMN `created_at` `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '记录时间';
