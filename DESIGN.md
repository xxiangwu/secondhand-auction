# 系统架构设计与第 3–6 周施工指南（DESIGN.md）

本文档用于指导你在 **第 3 周 – 第 6 周**（12.15 – 01.11）按模块亲手完成核心业务编码、Redis 改造、并发异步与 RocketMQ 演进，并沉淀可直接写入简历的工程素材与压测数据。

> 接口路径和请求/响应字段以 `docs/` 下两份接口文档为准，本文只讲业务规则、状态流转和关键 SQL。

---

## 一、核心状态机设计

### 1. 商品生命周期（`item.status`）

```text
发布商品 ──▶ PENDING_AUDIT（待审核）
                ├── 审核驳回 ──▶ REJECTED（卖家修改后重新送审 ──▶ PENDING_AUDIT）
                └── 审核通过 ─┬─ sale_mode=1 ──▶ ON_SALE（一口价在售） ──售罄──▶ SOLD
                             └─ sale_mode=2 ──▶ AUCTIONING（竞拍中） ──结拍──▶ SOLD（有人出价）/ UNSOLD（流拍）
```

- 竞拍从**审核通过时**才开始计时：`auction_start_time = 审核通过时间`，`auction_end_time = auction_start_time + auction_duration_minutes`。卖家发布时只选竞拍时长，不填结拍时间。
- 卖家可以主动下架（`CLOSED`）：一口价在售、竞拍中但还没人出价的商品；管理员可以强制下架未成交的违规商品。竞拍商品下架时，退还所有已冻结的保证金。下架同样用 CAS（如 `WHERE status = 'AUCTIONING' AND current_bidder_id IS NULL`），和并发的出价之间只会有一个成功。
- 订单取消时商品状态回退：一口价恢复库存，商品如果是 `SOLD` 则改回 `ON_SALE`；竞拍中标者违约，`SOLD ──▶ UNSOLD`；卖家超时未发货，商品直接 `CLOSED`。

### 2. 统一交易订单状态机（`trade_order.status`）

一口价下单与限时竞价中标**共用同一套状态机**，所有状态变更都应通过**前置状态条件更新（CAS）**保证幂等：

```sql
UPDATE trade_order
SET status = 'PAID', pay_time = #{now}, ship_expire_time = #{shipExpireTime}
WHERE order_no = #{orderNo} AND status = 'PENDING_PAY' AND pay_expire_time > #{now};
```

```text
PENDING_PAY（待支付：一口价 15 分钟，竞拍中标单 24 小时）
   ├── 支付成功 ──▶ PAID（待发货，72 小时内必须发货）
   │                 ├── 卖家发货 ──▶ SHIPPED（待收货，发货 7 天后自动确认）
   │                 │                 └── 买家确认收货 / 超时自动确认 ──▶ COMPLETED（向卖家结算 total_amount）
   │                 └── 超时未发货 ──▶ CANCELLED（全额退款给买家，商品 CLOSED）
   └── 买家主动取消 / 超时未付 ──▶ CANCELLED
        ├── 一口价订单：恢复 item.stock，商品如果是 SOLD 则改回 ON_SALE
        └── 竞拍中标单：中标者违约，保证金罚没并赔付给卖家（FORFEITED），商品 SOLD ──▶ UNSOLD
```

### 3. 竞拍保证金生命周期（`auction_deposit.status`）

```text
缴纳保证金 ──▶ FROZEN（冻结中）
   ├── 落标 / 流拍 / 商品被下架 ──▶ REFUNDED（解冻，退回可用余额）
   └── 中标：仍保持 FROZEN，等待付尾款
          ├── 付尾款 ──▶ DEDUCTED（从冻结余额扣除，抵扣货款）
          │                └── 卖家超时未发货，订单全额退款 ──▶ REFUNDED
          └── 超时未付 / 主动取消 ──▶ FORFEITED（罚没，赔付给卖家）
```

中标后不立即抵扣，而是等付尾款时再扣：中标者如果违约，罚没的就是这笔仍在冻结中的钱，每一步资金去向都有对应的流水。

---

## 二、第 3 周（12.15 – 12.21）：纯 Spring Boot 3 + MySQL 跑通 MVP

> 目标：不引入 Redis，先把全业务接口、事务一致性、RBAC 权限和策略模式跑通，并在 Knife4j / Apifox 测通全链路。

### Day 1：用户认证与模拟钱包模块
- **新建**：`AuthController`、`AuthService`、`WalletController`、`WalletService` + 对应 DTO/VO
- **接口清单**：
  - `POST /user/user/register`：校验用户名/手机号唯一，使用 `PasswordEncoder`（BCrypt）加密入库，**同一事务内**自动初始化一条 `user_wallet` 记录（余额 `0.00`）
  - `POST /user/user/login`：校验密码，调用 `JwtUtil.generateToken()` 返回 JWT
  - `GET /user/wallet/balance`：查询当前用户可用余额与冻结余额
  - `POST /user/wallet/recharge`：模拟充值（`available_balance += amount`），同步写入 `wallet_ledger`（`biz_type = RECHARGE`）
  - `GET /user/wallet/ledgers`：分页查询个人资金流水
- **资金流水记账规则**：每次余额变动都在同一事务里写一条流水。`amount` 记业务金额（始终为正数），`available_change` / `frozen_change` 分别记可用余额、冻结余额的带符号变动，`*_balance_after` 记变动后的余额快照。

  | biz_type | 场景 | biz_no | available_change | frozen_change |
  | :--- | :--- | :--- | :--- | :--- |
  | `RECHARGE` | 充值 | 充值单号 | +amount | 0 |
  | `FREEZE_DEPOSIT` | 缴纳保证金 | deposit_no | −amount | +amount |
  | `UNFREEZE_REFUND` | 落标 / 流拍 / 下架，退还保证金 | deposit_no | +amount | −amount |
  | `DEDUCT_DEPOSIT` | 中标者付尾款时，保证金抵扣货款 | order_no | 0 | −amount |
  | `PAY_ORDER` | 支付货款 / 尾款 | order_no | −amount | 0 |
  | `ORDER_REFUND` | 卖家超时未发货，全额退款给买家 | order_no | +amount | 0 |
  | `SETTLE_SELLER` | 确认收货，向卖家结算（卖家的流水） | order_no | +amount | 0 |
  | `FORFEIT_DEPOSIT` | 中标者违约，罚没保证金 | order_no | 0 | −amount |
  | `COMPENSATE_SELLER` | 罚没的保证金赔付给卖家（卖家的流水） | order_no | +amount | 0 |

  - 单个用户对账：`SUM(available_change) = available_balance`，`SUM(frozen_change) = frozen_balance`。
  - 全平台对账：所有钱包余额之和 + 处于 `PAID` / `SHIPPED` 的订单金额（平台代管、还没结算给卖家的钱）= 充值总额。
  - `uk_biz_idempotent (biz_no, biz_type)` 保证同一笔业务重复执行（接口重试、定时任务重复扫描）只记一次账。

### Day 2：二手商品发布、查询与 RBAC 审核
- **新建**：`ItemController`、`ItemService`
- **接口清单**：
  - `POST /user/item`（`USER`）：发布一口价或限时竞价商品，默认状态 `PENDING_AUDIT`。发布规则（在 Service 里用 `if` 判断，不满足就抛 `BusinessException`）：
    - 一口价：必填 `fixedPrice`（> 0）和 `stock`（≥ 1）；
    - 竞拍：必填 `startPrice`、`bidIncrement`、`depositAmount`（都 > 0），且 `depositAmount <= startPrice`：中标价至少是起拍价，这样尾款 = 中标价 − 保证金不会为负；必填 `auctionDurationMinutes`（10 ~ 10080，即 10 分钟到 7 天）。
    - 不让卖家填结拍时间：审核要排队，提前定死的结拍时间会被审核耗掉，甚至还没审核通过就已经过期。
  - `PUT /admin/item/{id}/audit`（`@RequireRole(UserRole.ADMIN)` + `@AuditLog`）：管理员审核通过或驳回（`REJECTED`）。通过时一口价流转至 `ON_SALE`；竞拍流转至 `AUCTIONING`，并设置 `auction_start_time = now`、`auction_end_time = now + auction_duration_minutes`。同样用 `WHERE status = 'PENDING_AUDIT'` 的 CAS 更新，防止重复审核
  - `GET /user/item/page`：公开分页筛选（按分类、交易模式、关键词、状态），用 MyBatis-Plus `Page<Item>`
  - `GET /user/item/{id}`：公开商品详情（含当前最高价、结拍倒计时、出价次数）。公开接口不返回审核意见，当前领先者只返回脱敏昵称（如 `淘***`），不返回用户 ID
- **设计取舍**：
  - **关键词搜索**：`title LIKE '%关键词%'` 以通配符开头，用不上索引，只能先靠 `status`、`category_id` 等条件缩小范围再逐行过滤。数据量小时够用；数据量大了可以改用 MySQL `FULLTEXT` 索引（中文要配 `ngram` 分词）或 Elasticsearch。
  - **宽表**：一口价字段和竞拍字段放在同一张 `item` 表，市场列表和详情一次单表查询就能拿到，不用联表；代价是部分字段在某种模式下恒为 `NULL`，必填项要在代码里按 `sale_mode` 校验。如果以后竞拍规则变复杂，可以把竞拍字段拆到 `item_auction` 子表。

### Day 3：策略模式实现「一口价直卖下单」与订单流转
- **新建**：`FixedPriceOrderStrategy`（实现 `TradeOrderStrategy`）、`OrderController`、`OrderService`
- **接口清单**：
  - `POST /user/order/fixed-price/{itemId}`：
    1. 校验商品为 `ON_SALE`、非卖家本人；
    2. 原子扣减库存（`UPDATE item SET stock = stock - 1 WHERE id = ? AND stock > 0 AND status = 'ON_SALE'`）；库存扣完后状态置 `SOLD`；
    3. 生成 `trade_order`（`payExpireTime = now + 15min`）
  - `PUT /user/order/{orderNo}/pay`：校验 `PENDING_PAY` 且未过 `payExpireTime`，同一事务内：
    - 一口价订单：扣减买家可用余额 `payable_amount`（= `total_amount`），写 `PAY_ORDER` 流水；
    - 竞拍中标单：先把冻结的保证金抵扣货款（冻结余额 −`deposit_deducted`，写 `DEDUCT_DEPOSIT` 流水，保证金 `FROZEN -> DEDUCTED`），再从可用余额扣尾款 `payable_amount`（写 `PAY_ORDER` 流水）；
    - 扣款在事务内用 `SELECT ... FOR UPDATE` 锁住钱包行（校验 `available_balance >= amount` 后再扣减并写流水），余额不足直接失败，不能扣成负数；若同一事务涉及双方钱包（如罚没赔付），按 `user_id` 升序加锁防死锁；
    - 订单 CAS 更新为 `PAID`，记录 `pay_time`，`ship_expire_time = pay_time + 72 小时`
  - `PUT /user/order/{orderNo}/cancel`（买家取消待支付订单）：`PENDING_PAY -> CANCELLED`，商品和保证金按上面的状态机回退
  - `PUT /user/order/{orderNo}/ship`（卖家发货）：`PAID -> SHIPPED`，记录 `ship_time`，`confirm_expire_time = ship_time + 7 天`
  - `PUT /user/order/{orderNo}/confirm`（买家确认收货）：`SHIPPED -> COMPLETED`，同事务给卖家钱包入账 `total_amount` 并写 `SETTLE_SELLER` 流水

### Day 4–5：限时竞价拍卖核心（保证金冻结 + 出价 + 防偷塔延时）
- **新建**：`AuctionController`、`AuctionService`、`AuctionSettleOrderStrategy`
- **接口清单**：
  - `POST /user/auction/{itemId}/deposit`：缴纳保证金（`available_balance -= deposit`，`frozen_balance += deposit`，插 `auction_deposit` + 写 `FREEZE_DEPOSIT` 流水，靠 `uk_item_user` 防止同一用户重复交保证金）
  - `POST /user/auction/{itemId}/bid`：竞拍出价（**核心事务**，整个方法加 `@Transactional`，用悲观锁让同一件商品的出价排队处理）：
    1. **锁住商品**：`SELECT * FROM item WHERE id = #{itemId} FOR UPDATE`（MyBatis-Plus 写法：`new LambdaQueryWrapper<Item>().eq(Item::getId, itemId).last("FOR UPDATE")`）。同一件商品的其他出价会停在这一步等待，直到当前事务提交；按主键只锁这一行，其他商品不受影响；
    2. **用 if 校验**，不满足就抛 `BusinessException`：商品是 `AUCTIONING`、当前时间 `< auction_end_time`、不是卖家本人、已缴保证金（`auction_deposit.status = 'FROZEN'`）；出价金额首次 `>= start_price`、之后 `>= current_bid_price + bid_increment`，不够高就提示"当前最高价 X，请至少出价 Y"。这一行已经锁住，读到的一定是最新价格，校验完到更新前不会有人插队；
    3. **防偷塔延时**：若 `Duration.between(now, item.getAuctionEndTime()).getSeconds() <= 60`，则 `auction_end_time` 加 2 分钟、`extend_count + 1`；
    4. **更新商品**：设置 `current_bid_price`、`current_bidder_id`、`bid_count + 1`，然后 `itemMapper.updateById(item)`；
    5. 插入 `auction_bid` 记录（触发了延时则 `triggered_extension = 1`）。`uk_item_bid_amount (item_id, bid_amount)` 唯一索引在数据库层兜底，同一商品不会出现两条同价出价；
    6. 方法结束、事务提交，锁自动释放，下一个排队的出价接着执行。
  - **为什么用悲观锁**：
    - 两人同时出价时，后到的请求会等前一个提交，再按最新价格判断：出价仍然有效就成功，确实不够高才失败（这种失败是拍卖规则要求的）。
    - `@Version` 乐观锁只要版本号变了就失败：两人同时出价 1300 和 1350，后执行的那个即使出价更高、完全有效，也会被拒绝，只能刷新重试。拍卖最后几秒冲突最多，这种误伤会很频繁。
    - 等待时间很短：一次出价只是查一行、改一行、插一行，几毫秒就提交。
    - 同一件商品同时出价的人特别多时，排队的请求会一直占着数据库连接；第 4 周加 Redisson 分布式锁，让请求先在 Redis 里排队。
  - `GET /user/auction/{itemId}/bids`：分页查看出价记录历史（公开接口，出价人只返回脱敏昵称）

### Day 6：结拍转单、超时处理（第 3 周定时兜底版）
- **新建**：`AuctionScheduleTask`、`OrderTimeoutTask`（`@Scheduled`）
- **结拍**：扫描 `sale_mode = 2 AND status = 'AUCTIONING' AND auction_end_time <= now` 的商品（命中 `idx_auction_end`），逐个处理：
  - 先 CAS 改状态：`UPDATE item SET status = 'SOLD' WHERE id = ? AND status = 'AUCTIONING' AND auction_end_time <= #{now} AND current_bidder_id IS NOT NULL`（无人出价时改为 `UNSOLD`，条件换成 `current_bidder_id IS NULL`）。条件里带上结拍时间：如果扫描之后有人在最后一刻出价触发了延时，这条更新影响 0 行，不会提前结拍；
  - 无人出价 → `UNSOLD`（流拍），退还所有 `FROZEN` 保证金；
  - 有人出价 → `SOLD`，调用 `AuctionSettleOrderStrategy` 生成中标订单（`depositDeducted = depositAmount`，`payableAmount = currentBidPrice - depositAmount`，`payExpireTime = now + 24 小时`）。中标者的保证金**保持 `FROZEN`**，付尾款时才抵扣；落标者的保证金退还（`FROZEN -> REFUNDED`，写 `UNFREEZE_REFUND` 流水），第 3 周先同步退还（**第 5 周改造成线程池异步批量退**）
- **超时处理**（每分钟扫描一次；与用户操作并发时，靠订单状态 CAS 保证只有一方成功）：
  1. 待支付超时：`status = 'PENDING_PAY' AND pay_expire_time <= now`（命中 `idx_status_pay_expire`）→ CAS 改为 `CANCELLED`（**第 6 周替换为 RocketMQ 延迟消息**）：
     - 一口价订单：回滚库存，商品如果是 `SOLD` 则改回 `ON_SALE`；
     - 竞拍中标单：保证金 `FROZEN -> FORFEITED`，中标者冻结余额减去保证金（`FORFEIT_DEPOSIT`），卖家可用余额加上保证金（`COMPENSATE_SELLER`），商品 `SOLD -> UNSOLD`。
  2. 发货超时：`status = 'PAID' AND ship_expire_time <= now`（命中 `idx_status_ship_expire`）→ CAS 改为 `CANCELLED`，把 `total_amount` 全额退给买家（`ORDER_REFUND`）；竞拍单的保证金 `DEDUCTED -> REFUNDED`（保证金付款时已抵扣进 `total_amount`，这笔退款已经包含它）；商品改为 `CLOSED`。
  3. 自动确认收货：`status = 'SHIPPED' AND confirm_expire_time <= now`（命中 `idx_status_confirm_expire`）→ 与买家确认收货走同一段代码：CAS 改为 `COMPLETED`，向卖家结算 `total_amount`（`SETTLE_SELLER`）。
- 以上每个操作都要能安全重试：订单 / 保证金的状态 CAS 保证业务只执行一次，流水的 `(biz_no, biz_type)` 唯一索引兜底防止重复记账。

### Day 7：联调、SQL 优化自检与 GitHub 规范提交
- 用 Knife4j（`http://localhost:8080/doc.html`）从注册 → 充值 → 发商品 → 审核 → 交保证金 → 多人竞拍 → 结拍 → 付尾款 → 发货 → 确认收货全流程跑通；再单独测两条异常链路：中标后不付尾款（保证金赔付卖家）、付款后卖家不发货（全额退款）；
- 挑出 3 条核心查询 SQL，用 `EXPLAIN` 验证命中了 `idx_status_mode_create_time`、`idx_auction_end`、`uk_item_bid_amount` 索引；
- 跑一遍对账 SQL：每个用户的 `SUM(available_change)`、`SUM(frozen_change)` 与钱包余额一致；
- 推送 GitHub，打上标签 `v0.1-week3-mvp`。

---

## 三、第 4 周（12.22 – 12.28）：学黑马点评 Redis 前 5 章，学一章改一章

在 `pom.xml` 中取消 `spring-boot-starter-data-redis` 与 `redisson-spring-boot-starter` 注释，按以下顺序逐章改造：

| 黑马点评章节 | 本项目对应改造点 | 简历/压测验证点 |
| :--- | :--- | :--- |
| 第 1 章：短信登录与双拦截器 | 拆分 `RefreshTokenInterceptor`（`/**` 续期 Redis TTL）+ `LoginCheckInterceptor`（拦截受保护接口） | 解决纯 JWT 无法主动踢下线、无法活跃自动续期问题 |
| 第 2 章：商户查询缓存（穿透/击穿/双写） | 给 `GET /user/item/{id}` 接入 Redis 缓存：空值缓存防穿透、互斥锁防击穿、改价/审核/出价时先更新 DB 再删缓存 | **JMeter 压测对比**：记录无缓存 vs 有缓存的 RT 与 QPS |
| 第 3 章：全局唯一 ID | 用 Redis `INCR` + 时间戳实现 `RedisIdWorker` 替代 UUID 生成有序递增 `order_no` / `deposit_no` | 保证订单号全局唯一、趋势递增（对 MySQL B+Tree 聚簇索引友好） |
| 第 4–5 章：一人一单 & Redisson 分布式锁 | 1. 一口价下单加 `RLock("lock:item:buy:" + itemId)`<br>2. 竞拍出价加 `RLock("lock:auction:bid:" + itemId)`（先拿锁再开事务，事务提交后再释放锁！）<br>加锁后第 3 周的 `stock > 0` 条件更新和出价的 `FOR UPDATE` 仍然保留，作为数据库层兜底 | **JMeter 500 并发压测**：验证 0 超卖、0 并发撞价 |

---

## 四、第 5–6 周（12.29 – 01.11）：异步并发、实时推价与 RocketMQ 演进

### 第 5 周（JUC 并发 + WebSocket）
1. **WebSocket 实时广播竞价动态**：在 `pom.xml` 打开 `spring-boot-starter-websocket`，新增端点 `/ws/auctions/{itemId}`；每次成功出价后实时向房间内所有围观用户推送 `{currentBidPrice, currentBidderNickname（脱敏）, bidCount, auctionEndTime, extended}`。
2. **自定义线程池异步批量退还落标保证金**：配置有界队列 `ThreadPoolExecutor`（清晰标注核心线程数、最大线程数、队列容量与拒绝策略）+ `CompletableFuture`，在竞拍结拍事务提交后异步并行退还所有未中标用户的保证金；依赖 `auction_deposit` 状态 CAS + `wallet_ledger` 唯一索引保障重试幂等。

### 第 6 周（RocketMQ + Docker Compose）
1. **待支付超时自动关单**：一口价下单、竞拍结拍生成中标单后发送 RocketMQ 延迟消息（15 分钟 / 24 小时），消费端校验 `status == PENDING_PAY` 后执行 CAS 关单（一口价恢复库存，竞拍单罚没保证金），替代每分钟全表扫描。
2. **动态延时结拍防误关单（核心杀手锏）**：
   - 审核通过开启竞拍时发送一条定时结拍消息，消息体里带上当时的 `auction_end_time`；
   - 发生结拍前 60 秒防偷塔延时后，更新 DB 的 `auction_end_time` 并补发新的延迟消息；
   - 消费端收到消息时**二次回查 DB 最新 `auction_end_time`**：已到结拍时间则执行 CAS 结拍；DB 里的结拍时间比消息里的晚，说明发生过延时、已经补发过新消息，直接丢弃旧消息；两者相同但还没到点，说明竞拍时长超过了延迟消息的最大延时（看 RocketMQ 版本和 broker 配置），按剩余时间再发一条。
3. **长时间超时继续用定时扫描**：发货超时（72 小时）和自动确认收货（7 天）延时太长，不适合用延迟消息，保留第 3 周的定时扫描（走 `idx_status_ship_expire` / `idx_status_confirm_expire` 索引）。结拍和关单的定时扫描也保留，作为消息丢失时的兜底。
4. **容器编排**：补写 `docker-compose.yml` 一键拉起 MySQL + Redis + RocketMQ + 后端镜像。

---

## 五、JMeter 压测记录表（第 4–6 周填写真实数据后放进 README 和简历）

| 压测场景 | 并发线程数 | 优化前 QPS / 平均 RT | 优化后 QPS / 平均 RT | 数据一致性结果 |
| :--- | :--- | :--- | :--- | :--- |
| 热门商品详情查询（无缓存 vs Redis） | 200 | 19,156 / 10ms（P99 60ms） | 28,418 / 6ms（P99 13ms） | 0 异常，缓存穿透/击穿防护生效（20s 56.8w 请求零 DB 读压） |
| 一口价高并发抢购同一商品 | 500 | 纯 MySQL 锁直击连接池（未测基线） | 601 / 582ms（P99 815ms） | 0 超卖，100 库存精确归 0，100 不重复买家单号连续递增（另验单买家 100 并发一人一单仅成 1 单） |
| 同一竞拍品高并发同时出价 | 500 | 纯 MySQL FOR UPDATE 排队（未测基线） | Redisson 锁 + FOR UPDATE 通过 | 0 同价撞单，item.bid_count 与 auction_bid 完全一致，价格严格单调递增（违例 = 0） |
