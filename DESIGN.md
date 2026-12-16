# 系统架构设计与第 3–6 周施工指南（DESIGN.md）

本文档用于指导你在 **第 3 周 – 第 6 周**（12.15 – 01.11）按模块亲手完成核心业务编码、Redis 改造、并发异步与 RocketMQ 演进，并沉淀可直接写入简历的工程素材与压测数据。

---

## 一、核心状态机设计

### 1. 商品生命周期（`item.status`）

```text
发布商品 ──▶ PENDING_AUDIT（待审核）
                ├── 审核驳回 ──▶ REJECTED
                └── 审核通过 ─┬─ sale_mode=1 ──▶ ON_SALE（一口价在售） ──售罄──▶ SOLD
                             └─ sale_mode=2 ──▶ AUCTIONING（竞拍中） ──结拍──▶ SOLD（有人出价）/ UNSOLD（流拍）
注：在售/未开拍状态可由卖家或管理员转为 CLOSED。
```

### 2. 统一交易订单状态机（`trade_order.status`）

一口价下单与限时竞价中标**共用同一套状态机**，所有状态变更都应通过**前置状态条件更新（CAS）**保证幂等：

```sql
UPDATE trade_order
SET status = 'PAID', paid_at = NOW()
WHERE id = #{id} AND status = 'PENDING_PAY';
```

```text
PENDING_PAY（待支付，15分钟超时自动取消）
   ├── 支付成功 ──▶ PAID（待发货） ──▶ SHIPPED（待收货） ──▶ COMPLETED（确认收货并向卖家结算打款）
   └── 主动取消 / 超时未付 ──▶ CANCELLED
        ├── 一口价订单：恢复 item.stock，状态恢复 ON_SALE
        └── 竞拍中标单：中标者违约拒付，保证金状态改为 FORFEITED
```

---

## 二、第 3 周（12.15 – 12.21）：纯 Spring Boot 3 + MySQL 跑通 MVP

> 目标：不引入 Redis，先把全业务接口、事务一致性、RBAC 权限和策略模式跑通，并在 Knife4j / Apifox 测通全链路。

### Day 1：用户认证与模拟钱包模块
- **新建**：`AuthController`、`AuthService`、`WalletController`、`WalletService` + 对应 DTO/VO
- **接口清单**：
  - `POST /api/auth/register`：校验用户名/手机号唯一，使用 `PasswordEncoder`（BCrypt）加密入库，**同一事务内**自动初始化一条 `user_wallet` 记录（余额 `0.00`）
  - `POST /api/auth/login`：校验密码，调用 `JwtUtil.generateToken()` 返回 JWT
  - `GET /api/wallet/me`：查询当前用户可用余额与冻结余额
  - `POST /api/wallet/recharge`：模拟充值（`available_balance += amount`），同步写入 `wallet_ledger`（`biz_type = RECHARGE`）
  - `GET /api/wallet/ledgers`：分页查询个人资金流水

### Day 2：二手商品发布、查询与 RBAC 审核
- **新建**：`ItemController`、`ItemService`
- **接口清单**：
  - `POST /api/items`（`USER`）：发布一口价或限时竞价商品（参数校验：一口价必填 `fixedPrice`，竞拍必填 `startPrice / bidIncrement / depositAmount / auctionEndTime`），默认状态 `PENDING_AUDIT`
  - `PUT /admin/item/{id}/audit`（`@RequireRole(UserRole.ADMIN)` + `@AuditLog`）：管理员审核通过（流转至 `ON_SALE` 或 `AUCTIONING`）或驳回（`REJECTED`）
  - `GET /api/items/public`：公开分页筛选（按分类、交易模式、关键词、状态），用 MyBatis-Plus `Page<Item>`
  - `GET /api/items/public/{id}`：公开商品详情（含当前最高价、结拍倒计时、出价次数）

### Day 3：策略模式实现「一口价直卖下单」与订单流转
- **新建**：`FixedPriceOrderStrategy`（实现 `TradeOrderStrategy`）、`OrderController`、`OrderService`
- **接口清单**：
  - `POST /api/orders/fixed-price/{itemId}`：
    1. 校验商品为 `ON_SALE`、非卖家本人；
    2. 原子扣减库存（`UPDATE item SET stock = stock - 1, version = version + 1 WHERE id = ? AND stock > 0 AND status = 'ON_SALE'`）；库存扣完后状态置 `SOLD`；
    3. 生成 `trade_order`（`payExpireTime = now + 15min`）
  - `POST /api/orders/{orderNo}/pay`：校验 `PENDING_PAY` 且未过 `payExpireTime`，扣减买家可用余额（乐观锁），写 `wallet_ledger`（`biz_no = orderNo, biz_type = PAY_ORDER`），订单 CAS 更新为 `PAID`
  - `POST /api/orders/{orderNo}/ship`（卖家发货）：`PAID -> SHIPPED`
  - `POST /api/orders/{orderNo}/confirm`（买家确认收货）：`SHIPPED -> COMPLETED`，同事务给卖家钱包入账并写 `SETTLE_SELLER` 流水

### Day 4–5：限时竞价拍卖核心（保证金冻结 + 出价 + 防偷塔延时）
- **新建**：`AuctionController`、`AuctionService`、`AuctionSettleOrderStrategy`
- **接口清单**：
  - `POST /api/auctions/{itemId}/deposit`：缴纳保证金（`available_balance -= deposit`，`frozen_balance += deposit`，插 `auction_deposit` + 写 `wallet_ledger`，靠 `uk_item_user` 防止同一用户重复交保证金）
  - `POST /api/auctions/{itemId}/bids`：竞拍出价（**核心事务**）：
    1. 校验商品 `AUCTIONING`、当前时间 `< auction_end_time`、非卖家本人、已缴保证金；
    2. 校验出价金额：首次出价 `>= start_price`，后续出价 `>= current_bid_price + bid_increment`；
    3. **防偷塔延时逻辑**：若 `Duration.between(now, item.getAuctionEndTime()).getSeconds() <= 60`，则将 `auctionEndTime` 延长 2 分钟、`extendCount + 1`，并在 `auction_bid` 标记 `triggeredExtension = 1`；
    4. 更新 `item`（利用 `@Version` 乐观锁防并发覆盖，更新失败抛 `AUCTION_BID_CONFLICT`），插入 `auction_bid` 记录
  - `GET /api/auctions/{itemId}/bids`：分页查看出价记录历史

### Day 6：结拍转单、超时关单（第 3 周定时兜底版）
- **新建**：`AuctionScheduleTask`（`@Scheduled`）
- **两件事**：
  1. 扫描已到 `auction_end_time` 的 `AUCTIONING` 商品：
     - 无人出价 → 更新为 `UNSOLD`；
     - 有人出价 → CAS 更新为 `SOLD`，调用 `AuctionSettleOrderStrategy` 生成中标订单（`depositDeducted = depositAmount`，`payableAmount = currentBidPrice - depositAmount`），中标者保证金置 `DEDUCTED`；第 3 周先同步退还落标者保证金（**第 5 周改造成线程池异步批量退**）
  2. 扫描已过 `pay_expire_time` 的 `PENDING_PAY` 订单：CAS 改为 `CANCELLED` 并回滚库存（**第 6 周替换为 RocketMQ 延迟消息**）

### Day 7：联调、SQL 优化自检与 GitHub 规范提交
- 用 Knife4j（`http://localhost:8080/doc.html`）从注册 → 充值 → 发商品 → 审核 → 交保证金 → 多人竞拍 → 结拍 → 付尾款 → 发货 → 确认收货全流程跑通；
- 挑出 3 条核心查询 SQL，用 `EXPLAIN` 验证命中了 `idx_status_mode_created`、`idx_auction_end`、`idx_item_amount` 索引；
- 推送 GitHub，打上标签 `v0.1-week3-mvp`。

---

## 三、第 4 周（12.22 – 12.28）：学黑马点评 Redis 前 5 章，学一章改一章

在 `pom.xml` 中取消 `spring-boot-starter-data-redis` 与 `redisson-spring-boot-starter` 注释，按以下顺序逐章改造：

| 黑马点评章节 | 本项目对应改造点 | 简历/压测验证点 |
| :--- | :--- | :--- |
| 第 1 章：短信登录与双拦截器 | 拆分 `RefreshTokenInterceptor`（`/**` 续期 Redis TTL）+ `LoginCheckInterceptor`（拦截受保护接口） | 解决纯 JWT 无法主动踢下线、无法活跃自动续期问题 |
| 第 2 章：商户查询缓存（穿透/击穿/双写） | 给 `GET /api/items/public/{id}` 接入 Redis 缓存：空值缓存防穿透、互斥锁防击穿、改价/审核/出价时先更新 DB 再删缓存 | **JMeter 压测对比**：记录无缓存 vs 有缓存的 RT 与 QPS |
| 第 3 章：全局唯一 ID | 用 Redis `INCR` + 时间戳实现 `RedisIdWorker` 替代 UUID 生成有序递增 `order_no` / `deposit_no` | 保证订单号全局唯一、趋势递增（对 MySQL B+Tree 聚簇索引友好） |
| 第 4–5 章：一人一单 & Redisson 分布式锁 | 1. 一口价下单加 `RLock("lock:item:buy:" + itemId)`<br>2. 竞拍出价加 `RLock("lock:auction:bid:" + itemId)`（先拿锁再开事务，事务提交后再释放锁！） | **JMeter 500 并发压测**：验证 0 超卖、0 并发撞价 |

---

## 四、第 5–6 周（12.29 – 01.11）：异步并发、实时推价与 RocketMQ 演进

### 第 5 周（JUC 并发 + WebSocket）
1. **WebSocket 实时广播竞价动态**：在 `pom.xml` 打开 `spring-boot-starter-websocket`，新增端点 `/ws/auctions/{itemId}`；每次成功出价后实时向房间内所有围观用户推送 `{currentBidPrice, currentBidderName, bidCount, auctionEndTime, extended}`。
2. **自定义线程池异步批量退还落标保证金**：配置有界队列 `ThreadPoolExecutor`（清晰标注核心线程数、最大线程数、队列容量与拒绝策略）+ `CompletableFuture`，在竞拍结拍事务提交后异步并行退还所有未中标用户的保证金；依赖 `auction_deposit` 状态 CAS + `wallet_ledger` 唯一索引保障重试幂等。

### 第 6 周（RocketMQ + Docker Compose）
1. **一口价 15 分钟超时自动关单**：下单成功发送 RocketMQ 延迟消息，消费端校验 `status == PENDING_PAY` 后执行 CAS 关单与恢复库存（彻底替代每分钟全表扫描）。
2. **动态延时结拍防误关单（核心杀手锏）**：
   - 审核通过开启竞拍时发送一条定时结拍消息；
   - 发生结拍前 60 秒防偷塔延时后，更新 DB 的 `auction_end_time` 并补发新的延迟消息；
   - 消费端收到消息时**二次回查 DB 最新 `auction_end_time`**：若 `now < auction_end_time` 则直接丢弃旧消息；若到达结拍时间则执行 CAS 结拍。
3. **容器编排**：补写 `docker-compose.yml` 一键拉起 MySQL + Redis + RocketMQ + 后端镜像。

---

## 五、JMeter 压测记录表（第 4–6 周填写真实数据后放进 README 和简历）

| 压测场景 | 并发线程数 | 优化前 QPS / 平均 RT | 优化后 QPS / 平均 RT | 数据一致性结果 |
| :--- | :--- | :--- | :--- | :--- |
| 热门商品详情查询（无缓存 vs Redis） | 200 | 待测试 | 待测试 | 缓存穿透/击穿防护生效 |
| 一口价高并发抢购同一商品 | 500 | 待测试 | 待测试 | 0 超卖，库存最终 = 0 |
| 同一竞拍品高并发同时出价 | 500 | 待测试 | 待测试 | 0 同价撞单，价格严格单调递增 |
