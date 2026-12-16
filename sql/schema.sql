-- ============================================================
-- 二手好物交易与限时竞价拍卖平台（secondhand-auction）初始化脚本
-- 9 张核心表 + 初始分类 + 测试账号（密码统一 123456）+ 示例商品
-- 所有时间字段统一使用 *_time 命名规范
-- ============================================================

CREATE DATABASE IF NOT EXISTS `secondhand_auction` DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;
USE `secondhand_auction`;

-- 1. 系统用户与 RBAC 角色表（C2C 模式下普通用户 USER 既是买家也是卖家）
CREATE TABLE IF NOT EXISTS `sys_user` (
  `id` bigint NOT NULL AUTO_INCREMENT COMMENT '用户ID',
  `username` varchar(50) NOT NULL COMMENT '登录用户名（唯一）',
  `password_hash` varchar(100) NOT NULL COMMENT 'BCrypt 加密后的密码',
  `nickname` varchar(50) NOT NULL COMMENT '昵称',
  `phone` varchar(20) DEFAULT NULL COMMENT '手机号（唯一）',
  `avatar_url` varchar(512) DEFAULT NULL COMMENT '头像URL（阿里云 OSS）',
  `role` varchar(20) NOT NULL DEFAULT 'USER' COMMENT '角色：USER（普通用户，买/卖合一）/ ADMIN（平台管理员）',
  `status` tinyint NOT NULL DEFAULT '1' COMMENT '状态：1-正常，0-禁用',
  `deleted` tinyint NOT NULL DEFAULT '0' COMMENT '逻辑删除：0-未删，1-已删',
  `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `update_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_username` (`username`),
  UNIQUE KEY `uk_phone` (`phone`),
  KEY `idx_role_status` (`role`, `status`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='系统用户与RBAC角色表';

-- 2. 商品分类表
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

-- 3. 用户模拟钱包表
CREATE TABLE IF NOT EXISTS `user_wallet` (
  `id` bigint NOT NULL AUTO_INCREMENT COMMENT '钱包ID',
  `user_id` bigint NOT NULL COMMENT '所属用户ID',
  `available_balance` decimal(12,2) NOT NULL DEFAULT '0.00' COMMENT '可用余额（元）',
  `frozen_balance` decimal(12,2) NOT NULL DEFAULT '0.00' COMMENT '冻结保证金（元）',
  `version` int NOT NULL DEFAULT '0' COMMENT '乐观锁版本号（防并发扣负）',
  `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `update_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_user_id` (`user_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='用户模拟钱包表（可用余额与冻结保证金分离）';

-- 4. 不可变资金账务流水表
CREATE TABLE IF NOT EXISTS `wallet_ledger` (
  `id` bigint NOT NULL AUTO_INCREMENT COMMENT '流水ID',
  `user_id` bigint NOT NULL COMMENT '用户ID',
  `biz_no` varchar(64) NOT NULL COMMENT '业务单号（订单号/保证金单号/充值单号）',
  `biz_type` varchar(32) NOT NULL COMMENT '流水类型：RECHARGE/FREEZE_DEPOSIT/UNFREEZE_REFUND/DEDUCT_DEPOSIT/PAY_ORDER/SETTLE_SELLER/ORDER_REFUND',
  `amount` decimal(12,2) NOT NULL COMMENT '变动金额（正数入账，负数出账/冻结）',
  `available_balance_after` decimal(12,2) NOT NULL COMMENT '变动后可用余额快照',
  `frozen_balance_after` decimal(12,2) NOT NULL COMMENT '变动后冻结余额快照',
  `remark` varchar(255) DEFAULT NULL COMMENT '账务备注',
  `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '记账时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_biz_idempotent` (`biz_no`, `biz_type`),
  KEY `idx_user_create_time` (`user_id`, `create_time`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='不可变资金账务流水表';

-- 5. 二手商品与竞拍信息表
CREATE TABLE IF NOT EXISTS `item` (
  `id` bigint NOT NULL AUTO_INCREMENT COMMENT '商品ID',
  `seller_id` bigint NOT NULL COMMENT '卖家用户ID',
  `title` varchar(120) NOT NULL COMMENT '商品标题',
  `category_id` bigint NOT NULL COMMENT '商品分类ID（关联 category.id）',
  `description` text COMMENT '商品详细描述与成色说明',
  `cover_image_url` varchar(512) DEFAULT NULL COMMENT '封面图URL（阿里云 OSS）',
  `sale_mode` tinyint NOT NULL COMMENT '交易模式：1-一口价直卖，2-限时竞价拍卖',
  `status` varchar(24) NOT NULL DEFAULT 'PENDING_AUDIT' COMMENT '状态：PENDING_AUDIT/ON_SALE/AUCTIONING/SOLD/UNSOLD/CLOSED/REJECTED',
  `fixed_price` decimal(12,2) DEFAULT NULL COMMENT '一口价金额（sale_mode=1 必填）',
  `stock` int NOT NULL DEFAULT '1' COMMENT '库存数量',
  `start_price` decimal(12,2) DEFAULT NULL COMMENT '起拍价（sale_mode=2 必填）',
  `bid_increment` decimal(12,2) DEFAULT NULL COMMENT '最小加价幅度（sale_mode=2 必填）',
  `deposit_amount` decimal(12,2) DEFAULT NULL COMMENT '参拍需冻结的保证金（sale_mode=2 必填）',
  `current_bid_price` decimal(12,2) DEFAULT NULL COMMENT '当前最高出价（无人出价时为NULL）',
  `current_bidder_id` bigint DEFAULT NULL COMMENT '当前最高出价人用户ID',
  `bid_count` int NOT NULL DEFAULT '0' COMMENT '累计出价次数',
  `auction_start_time` datetime DEFAULT NULL COMMENT '竞拍开始时间',
  `auction_end_time` datetime DEFAULT NULL COMMENT '竞拍当前结拍时间（防偷塔延时后会动态顺延）',
  `extend_count` int NOT NULL DEFAULT '0' COMMENT '防偷塔延时次数',
  `auditor_id` bigint DEFAULT NULL COMMENT '审核管理员ID',
  `audit_remark` varchar(255) DEFAULT NULL COMMENT '审核意见/驳回原因',
  `version` int NOT NULL DEFAULT '0' COMMENT '乐观锁版本号（防并发超卖与并发撞价）',
  `deleted` tinyint NOT NULL DEFAULT '0' COMMENT '逻辑删除：0-未删，1-已删',
  `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `update_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (`id`),
  KEY `idx_category_status` (`category_id`, `status`),
  KEY `idx_status_mode_create_time` (`status`, `sale_mode`, `create_time`),
  KEY `idx_auction_end` (`sale_mode`, `status`, `auction_end_time`),
  KEY `idx_seller_create_time` (`seller_id`, `create_time`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='二手商品与竞拍信息表';

-- 6. 竞拍保证金记录表
CREATE TABLE IF NOT EXISTS `auction_deposit` (
  `id` bigint NOT NULL AUTO_INCREMENT COMMENT '记录ID',
  `deposit_no` varchar(64) NOT NULL COMMENT '保证金业务单号（关联资金流水幂等键）',
  `item_id` bigint NOT NULL COMMENT '竞拍商品ID',
  `user_id` bigint NOT NULL COMMENT '参拍用户ID',
  `amount` decimal(12,2) NOT NULL COMMENT '冻结保证金金额',
  `status` varchar(20) NOT NULL DEFAULT 'FROZEN' COMMENT '状态：FROZEN/DEDUCTED/REFUNDED/FORFEITED',
  `refund_time` datetime DEFAULT NULL COMMENT '退还时间',
  `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '缴纳时间',
  `update_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_deposit_no` (`deposit_no`),
  UNIQUE KEY `uk_item_user` (`item_id`, `user_id`),
  KEY `idx_item_status` (`item_id`, `status`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='竞拍保证金记录表';

-- 7. 竞拍出价历史记录表
CREATE TABLE IF NOT EXISTS `auction_bid` (
  `id` bigint NOT NULL AUTO_INCREMENT COMMENT '出价记录ID',
  `item_id` bigint NOT NULL COMMENT '竞拍商品ID',
  `bidder_id` bigint NOT NULL COMMENT '出价用户ID',
  `bid_amount` decimal(12,2) NOT NULL COMMENT '本次出价金额',
  `triggered_extension` tinyint NOT NULL DEFAULT '0' COMMENT '是否触发结拍前60秒防偷塔延时：0-否，1-是',
  `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '出价时间',
  PRIMARY KEY (`id`),
  KEY `idx_item_amount` (`item_id`, `bid_amount` DESC, `create_time`),
  KEY `idx_bidder_create_time` (`bidder_id`, `create_time`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='竞拍出价历史记录表';

-- 8. 统一交易订单表（一口价与竞拍中标共用）
CREATE TABLE IF NOT EXISTS `trade_order` (
  `id` bigint NOT NULL AUTO_INCREMENT COMMENT '订单ID',
  `order_no` varchar(64) NOT NULL COMMENT '全局唯一订单号',
  `item_id` bigint NOT NULL COMMENT '商品ID',
  `seller_id` bigint NOT NULL COMMENT '卖家ID',
  `buyer_id` bigint NOT NULL COMMENT '买家/中标人ID',
  `sale_mode` tinyint NOT NULL COMMENT '来源交易模式：1-一口价直卖，2-限时竞价中标',
  `total_amount` decimal(12,2) NOT NULL COMMENT '成交总金额',
  `deposit_deducted` decimal(12,2) NOT NULL DEFAULT '0.00' COMMENT '已抵扣保证金金额（竞拍中标时 > 0）',
  `payable_amount` decimal(12,2) NOT NULL COMMENT '还需支付尾款 = total_amount - deposit_deducted',
  `status` varchar(24) NOT NULL DEFAULT 'PENDING_PAY' COMMENT '状态机：PENDING_PAY -> PAID -> SHIPPED -> COMPLETED / CANCELLED',
  `shipping_address` varchar(255) DEFAULT NULL COMMENT '买家收货信息（选填快照）',
  `tracking_no` varchar(64) DEFAULT NULL COMMENT '卖家发货快递单号（选填）',
  `pay_expire_time` datetime NOT NULL COMMENT '支付截止时间（默认下单后15分钟，超时自动关单）',
  `pay_time` datetime DEFAULT NULL COMMENT '支付完成时间',
  `ship_time` datetime DEFAULT NULL COMMENT '卖家发货时间',
  `complete_time` datetime DEFAULT NULL COMMENT '确认收货完成时间',
  `cancel_time` datetime DEFAULT NULL COMMENT '取消时间',
  `cancel_reason` varchar(128) DEFAULT NULL COMMENT '取消原因',
  `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '下单时间',
  `update_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_order_no` (`order_no`),
  KEY `idx_buyer_status_create_time` (`buyer_id`, `status`, `create_time`),
  KEY `idx_seller_status_create_time` (`seller_id`, `status`, `create_time`),
  KEY `idx_status_expire` (`status`, `pay_expire_time`),
  KEY `idx_item_id` (`item_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='统一交易订单表（一口价与竞拍中标共用）';

-- 9. 关键业务操作审计日志表
CREATE TABLE IF NOT EXISTS `operation_log` (
  `id` bigint NOT NULL AUTO_INCREMENT COMMENT '日志ID',
  `operator_id` bigint DEFAULT NULL COMMENT '操作人用户ID',
  `operator_role` varchar(20) DEFAULT NULL COMMENT '操作人角色',
  `module` varchar(50) NOT NULL COMMENT '业务模块（如：ITEM_AUDIT / USER_ADMIN / ORDER / AUCTION）',
  `action` varchar(80) NOT NULL COMMENT '具体动作描述',
  `request_uri` varchar(255) DEFAULT NULL COMMENT '请求URI',
  `request_params` varchar(1000) DEFAULT NULL COMMENT '截断后的关键请求参数',
  `success` tinyint NOT NULL DEFAULT '1' COMMENT '是否执行成功：1-成功，0-异常',
  `error_message` varchar(500) DEFAULT NULL COMMENT '失败异常信息',
  `cost_ms` bigint NOT NULL DEFAULT '0' COMMENT '接口耗时（毫秒）',
  `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '记录时间',
  PRIMARY KEY (`id`),
  KEY `idx_operator_create_time` (`operator_id`, `create_time`),
  KEY `idx_module_create_time` (`module`, `create_time`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='关键业务操作审计日志表';

-- ==================== 初始测试数据（密码统一为 123456） ====================
INSERT IGNORE INTO `sys_user` (`id`, `username`, `password_hash`, `nickname`, `phone`, `role`, `status`) VALUES
(1, 'admin', '$2a$10$/DvXtIC6GVjSQgPLhhWex.xjZjlXOiEiyXdRb8K2kcERRPSUHMLAy', '平台管理员', '13800000001', 'ADMIN', 1),
(3, 'seller01', '$2a$10$/DvXtIC6GVjSQgPLhhWex.xjZjlXOiEiyXdRb8K2kcERRPSUHMLAy', '数码卖家小陈', '13800000003', 'USER', 1),
(4, 'buyer01', '$2a$10$/DvXtIC6GVjSQgPLhhWex.xjZjlXOiEiyXdRb8K2kcERRPSUHMLAy', '淘物买家小林', '13800000004', 'USER', 1),
(5, 'buyer02', '$2a$10$/DvXtIC6GVjSQgPLhhWex.xjZjlXOiEiyXdRb8K2kcERRPSUHMLAy', '竞拍买家小周', '13800000005', 'USER', 1);

INSERT IGNORE INTO `user_wallet` (`id`, `user_id`, `available_balance`, `frozen_balance`) VALUES
(1, 1, 10000.00, 0.00),
(3, 3, 5000.00, 0.00),
(4, 4, 20000.00, 0.00),
(5, 5, 20000.00, 0.00);

INSERT IGNORE INTO `category` (`id`, `name`, `sort`, `status`) VALUES
(1, '数码相机', 1, 1),
(2, '游戏机', 2, 1),
(3, '手机电脑', 3, 1),
(4, '户外装备', 4, 1),
(5, '潮玩手办', 5, 1),
(6, '闲置图书', 6, 1);

INSERT IGNORE INTO `item` (`id`, `seller_id`, `title`, `category_id`, `description`, `sale_mode`, `status`, `fixed_price`, `stock`, `start_price`, `bid_increment`, `deposit_amount`, `auction_start_time`, `auction_end_time`, `auditor_id`, `audit_remark`) VALUES
(1, 3, '索尼 A7C2 微单机身 98新 仅快门1800次', 1, '自用国行在保，箱说齐全无磕碰，支持验机。', 1, 'ON_SALE', 11800.00, 1, NULL, NULL, NULL, NULL, NULL, 1, '成色清晰，审核通过'),
(2, 3, 'Nintendo Switch OLED 日版限定机（含塞尔达卡带）', 2, '限时竞价拍卖，箱说配件齐全，屏幕已贴钢化膜，结拍前60秒出价自动延时2分钟。', 2, 'AUCTIONING', NULL, 1, 1200.00, 50.00, 200.00, NOW(), DATE_ADD(NOW(), INTERVAL 24 HOUR), 1, '高价值竞拍品核验通过');
