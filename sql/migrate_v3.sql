-- ============================================================
-- 数据库升级脚本（v2 -> v3）：修复设计评审中发现的问题
-- 适用：已经按 schema.sql（或 v2 升级脚本）建好库的本地环境，只需执行一次。
-- 全新安装直接执行 schema.sql 即可，不需要这个脚本。
--
-- 1. sys_user 去掉逻辑删除字段（账号只有启用/禁用，避免与用户名、手机号唯一索引冲突）
-- 2. user_wallet 去掉 version 字段（钱包变动改用事务内 SELECT ... FOR UPDATE 悲观行锁，保证余额与流水快照强一致）
-- 3. wallet_ledger 拆出可用余额变动、冻结余额变动两列，amount 改为始终为正的业务金额，并补初始余额流水
-- 3. item 新增竞拍时长 auction_duration_minutes（审核通过时再计算结拍时间），去掉用不上的 version 字段（出价改用悲观锁，其他修改都靠条件更新）
-- 4. auction_bid 用 (item_id, bid_amount) 唯一索引替换原普通索引，数据库层兜底防撞价
-- 5. trade_order 新增发货截止时间、自动确认收货时间及对应索引
-- 6. 同步更新字段注释（保证升级后的表结构与 schema.sql 完全一致）
-- ============================================================

USE secondhand_auction;

-- 1. sys_user：去掉逻辑删除。之前被逻辑删除的账号先转成"禁用"，避免删字段后重新变成可登录
UPDATE `sys_user` SET `status` = 0 WHERE `deleted` = 1;
ALTER TABLE `sys_user`
  DROP COLUMN `deleted`,
  MODIFY COLUMN `status` tinyint NOT NULL DEFAULT '1' COMMENT '状态：1-正常，0-禁用（账号不做删除，封禁/注销都用禁用表示，避免与用户名、手机号唯一索引冲突）';

-- 2. user_wallet：去掉 version 字段（钱包变动统一走事务内行锁 SELECT ... FOR UPDATE）
ALTER TABLE `user_wallet`
  DROP COLUMN `version`;

-- 3. wallet_ledger：拆分两个账户的变动
ALTER TABLE `wallet_ledger`
  ADD COLUMN `available_change` decimal(12,2) NOT NULL DEFAULT '0.00' COMMENT '本笔可用余额变动（带正负号：入账为正，扣减为负）' AFTER `amount`,
  ADD COLUMN `frozen_change` decimal(12,2) NOT NULL DEFAULT '0.00' COMMENT '本笔冻结余额变动（带正负号：冻结为正，解冻/扣除为负）' AFTER `available_change`;

-- 旧数据回填：目前还没有资金相关代码，这张表一般是空的；
-- 如果有手工插入的测试流水，按旧规则（正数入账、负数出账/冻结）换算。
-- MySQL 按从左到右的顺序赋值，amount 放在最后，前面两列用的还是旧的 amount。
UPDATE `wallet_ledger` SET
  `available_change` = CASE `biz_type` WHEN 'DEDUCT_DEPOSIT' THEN 0 ELSE `amount` END,
  `frozen_change` = CASE `biz_type`
      WHEN 'FREEZE_DEPOSIT' THEN -`amount`
      WHEN 'UNFREEZE_REFUND' THEN -`amount`
      WHEN 'DEDUCT_DEPOSIT' THEN `amount`
      ELSE 0 END,
  `amount` = ABS(`amount`);

ALTER TABLE `wallet_ledger`
  MODIFY COLUMN `biz_type` varchar(32) NOT NULL COMMENT '流水类型：RECHARGE/FREEZE_DEPOSIT/UNFREEZE_REFUND/DEDUCT_DEPOSIT/PAY_ORDER/SETTLE_SELLER/ORDER_REFUND/FORFEIT_DEPOSIT/COMPENSATE_SELLER',
  MODIFY COLUMN `amount` decimal(12,2) NOT NULL COMMENT '业务金额（始终为正数，如充值 100、冻结保证金 200）';

-- 还没有任何流水的钱包，把当前余额记成一条初始充值流水，保证"流水变动之和 = 钱包余额"
INSERT IGNORE INTO `wallet_ledger` (`user_id`, `biz_no`, `biz_type`, `amount`, `available_change`, `frozen_change`, `available_balance_after`, `frozen_balance_after`, `remark`)
SELECT w.`user_id`, CONCAT('INIT-', w.`user_id`), 'RECHARGE', w.`available_balance`, w.`available_balance`, 0.00, w.`available_balance`, w.`frozen_balance`, '初始测试余额'
FROM `user_wallet` w
WHERE NOT EXISTS (SELECT 1 FROM `wallet_ledger` l WHERE l.`user_id` = w.`user_id`);

-- 3. item：新增竞拍时长，去掉 version 字段，并同步字段注释
ALTER TABLE `item`
  ADD COLUMN `auction_duration_minutes` int DEFAULT NULL COMMENT '竞拍时长（分钟，sale_mode=2 必填，10~10080）；审核通过时才据此计算结拍时间' AFTER `deposit_amount`,
  MODIFY COLUMN `deposit_amount` decimal(12,2) DEFAULT NULL COMMENT '参拍需冻结的保证金（sale_mode=2 必填，且不能大于起拍价，保证尾款不为负）',
  MODIFY COLUMN `auction_start_time` datetime DEFAULT NULL COMMENT '竞拍开始时间（= 审核通过时间）',
  MODIFY COLUMN `auction_end_time` datetime DEFAULT NULL COMMENT '竞拍当前结拍时间（审核通过时 = 开始时间 + 竞拍时长，防偷塔延时后会动态顺延）',
  DROP COLUMN `version`;

-- 已有的竞拍商品按原来的开始/结束时间回填时长（限制在 10 ~ 10080 分钟）
UPDATE `item`
SET `auction_duration_minutes` = LEAST(GREATEST(TIMESTAMPDIFF(MINUTE, COALESCE(`auction_start_time`, `create_time`), `auction_end_time`), 10), 10080)
WHERE `sale_mode` = 2 AND `auction_end_time` IS NOT NULL AND `auction_duration_minutes` IS NULL;

-- 还没审核通过的竞拍商品，按新规则在审核通过时才设置开始/结拍时间
UPDATE `item` SET `auction_start_time` = NULL, `auction_end_time` = NULL
WHERE `sale_mode` = 2 AND `status` IN ('PENDING_AUDIT', 'REJECTED');

-- 4. auction_deposit：同步状态注释
ALTER TABLE `auction_deposit`
  MODIFY COLUMN `status` varchar(20) NOT NULL DEFAULT 'FROZEN' COMMENT '状态：FROZEN（冻结中，含中标待付尾款）/DEDUCTED（付尾款时抵扣）/REFUNDED（已退还）/FORFEITED（中标违约罚没并赔付卖家）';

-- 5. auction_bid：唯一索引替换普通索引
-- 出价严格递增，正常不会有同价记录；如果这一步报 Duplicate entry，说明已有同价出价的脏数据，需要先清理
ALTER TABLE `auction_bid`
  DROP INDEX `idx_item_amount`,
  ADD UNIQUE KEY `uk_item_bid_amount` (`item_id`, `bid_amount`) COMMENT '出价严格递增，同一商品同一价格只能有一条，数据库层兜底防撞价';

-- 6. trade_order：新增发货截止时间、自动确认收货时间，并同步字段注释
ALTER TABLE `trade_order`
  ADD COLUMN `ship_expire_time` datetime DEFAULT NULL COMMENT '发货截止时间（支付成功后 + 72 小时，超时未发货自动取消并全额退款）' AFTER `pay_expire_time`,
  ADD COLUMN `confirm_expire_time` datetime DEFAULT NULL COMMENT '自动确认收货时间（卖家发货后 + 7 天，到期自动确认并结算给卖家）' AFTER `ship_expire_time`,
  MODIFY COLUMN `deposit_deducted` decimal(12,2) NOT NULL DEFAULT '0.00' COMMENT '保证金抵扣金额（竞拍中标单 = 保证金，付尾款时才从冻结余额真正扣除）',
  MODIFY COLUMN `status` varchar(24) NOT NULL DEFAULT 'PENDING_PAY' COMMENT '状态机：PENDING_PAY -> PAID -> SHIPPED -> COMPLETED，PENDING_PAY / PAID 可转 CANCELLED',
  MODIFY COLUMN `pay_expire_time` datetime NOT NULL COMMENT '支付截止时间（一口价下单后 15 分钟，竞拍中标单结拍后 24 小时，超时自动关单）',
  RENAME INDEX `idx_status_expire` TO `idx_status_pay_expire`,
  ADD KEY `idx_status_ship_expire` (`status`, `ship_expire_time`),
  ADD KEY `idx_status_confirm_expire` (`status`, `confirm_expire_time`);

-- 已支付 / 已发货的旧订单回填截止时间
UPDATE `trade_order` SET `ship_expire_time` = DATE_ADD(`pay_time`, INTERVAL 72 HOUR)
WHERE `status` = 'PAID' AND `pay_time` IS NOT NULL AND `ship_expire_time` IS NULL;
UPDATE `trade_order` SET `confirm_expire_time` = DATE_ADD(`ship_time`, INTERVAL 7 DAY)
WHERE `status` = 'SHIPPED' AND `ship_time` IS NOT NULL AND `confirm_expire_time` IS NULL;
