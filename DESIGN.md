# 系统架构设计（DESIGN.md）

本文档说明系统的状态流转、资金记账规则和并发控制方案，以及从基础版本到 Redis 改造、异步并发、RocketMQ 的演进过程与压测数据。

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
- 卖家可以主动下架（`CLOSED`）：一口价在售、竞拍中但还没人出价的商品；管理员可以强制下架未成交的违规商品。竞拍商品下架时，退还所有已冻结的保证金。下架和出价一样，先用 `SELECT ... FOR UPDATE` 锁住商品行再判断，两者不会同时执行；卖家下架的更新语句还带 `status = 'AUCTIONING' AND current_bidder_id IS NULL` 条件，已经有人出价就下架失败。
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

## 二、基础版本：纯 Spring Boot 3 + MySQL

> 基础版本不引入 Redis，只用 MySQL 实现全业务接口、事务一致性、RBAC 权限和策略模式，用 Knife4j / Apifox 做全链路测试。对应 Git 标签 `v0.1-week3-mvp`。

### 1. 用户认证与模拟钱包模块
- **主要类**：`UserController`、`UserService`（用户注册登录），`AuthController`、`AuthService`（管理端登录），`WalletController`、`UserWalletService`（钱包）+ 对应 DTO/VO
- **接口清单**：
  - `POST /user/user/register`：校验用户名/手机号唯一，使用 `PasswordEncoder`（BCrypt）加密入库，**同一事务内**自动初始化一条 `user_wallet` 记录（余额 `0.00`）
  - `POST /user/user/login`：校验密码，调用 `JwtUtil.generateToken()` 返回 JWT（**Redis 改造后换成随机 token，登录信息存 Redis**，见第三节）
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

### 2. 二手商品发布、查询与 RBAC 审核
- **主要类**：`ItemController`、`UserItemService`（发布、查询、下架），`AuditController`、`AuditItemService`（审核、强制下架）
- **接口清单**：
  - `POST /user/item`（`USER`）：发布一口价或限时竞价商品，默认状态 `PENDING_AUDIT`。发布规则（在 Service 里用 `if` 判断，不满足就抛 `BusinessException`）：
    - 一口价：必填 `fixedPrice`（> 0）和 `stock`（≥ 1）；
    - 竞拍：必填 `startPrice`、`bidIncrement`、`depositAmount`（都 > 0），且 `depositAmount <= startPrice`：中标价至少是起拍价，这样尾款 = 中标价 − 保证金不会为负；必填 `auctionDurationMinutes`（10 ~ 10080，即 10 分钟到 7 天）。
    - 不让卖家填结拍时间：审核要排队，提前定死的结拍时间会被审核耗掉，甚至还没审核通过就已经过期。
  - `PUT /admin/item/{id}/audit`（`@RequireRole(UserRole.ADMIN)` + `@AuditLog`）：管理员审核通过或驳回（`REJECTED`）。通过时一口价流转至 `ON_SALE`；竞拍流转至 `AUCTIONING`，并设置 `auction_start_time = now`、`auction_end_time = now + auction_duration_minutes`。同样用 `WHERE status = 'PENDING_AUDIT'` 的 CAS 更新，防止重复审核
  - `GET /user/item/page`：公开分页筛选（按分类、交易模式、关键词、状态），用 MyBatis-Plus 的 `Page<ItemQueryVO>` 分页，SQL 写在 `ItemMapper.xml`
  - `GET /user/item/{id}`：公开商品详情（含当前最高价、结拍时间、出价次数）。公开接口不返回审核意见，当前领先者只返回脱敏昵称（如 `淘***`），不返回用户 ID
- **设计取舍**：
  - **关键词搜索**：`title LIKE '%关键词%'` 以通配符开头，用不上索引，只能先靠 `status`、`category_id` 等条件缩小范围再逐行过滤。数据量小时够用；数据量大了可以改用 MySQL `FULLTEXT` 索引（中文要配 `ngram` 分词）或 Elasticsearch。
  - **宽表**：一口价字段和竞拍字段放在同一张 `item` 表，市场列表和详情不用再联一张竞拍表，只需联分类表和用户表取分类名、昵称；代价是部分字段在某种模式下恒为 `NULL`，必填项要在代码里按 `sale_mode` 校验。如果以后竞拍规则变复杂，可以把竞拍字段拆到 `item_auction` 子表。

### 3. 策略模式实现「一口价直卖下单」与订单流转
- **主要类**：`FixedPriceOrderStrategy`（实现 `TradeOrderStrategy`）、`OrderController`、`UserOrderService`
- **接口清单**：
  - `POST /user/order/fixed-price/{itemId}`：
    1. 校验商品为 `ON_SALE`、非卖家本人；
    2. 原子扣减库存（`UPDATE item SET status = IF(stock = 1, 'SOLD', status), stock = stock - 1 WHERE id = ? AND status = 'ON_SALE' AND stock > 0 AND deleted = 0`）；扣到 0 时，同一条 SQL 把状态改成 `SOLD`；
    3. 生成 `trade_order`（`payExpireTime = now + 15min`）
  - `PUT /user/order/{orderNo}/pay`：校验 `PENDING_PAY` 且未过 `payExpireTime`，同一事务内先改订单状态、再扣款：
    - 订单 CAS 更新为 `PAID`，记录 `pay_time`，`ship_expire_time = pay_time + 72 小时`；更新影响 0 行就报错，不会重复扣款；
    - 一口价订单：扣减买家可用余额 `payable_amount`（= `total_amount`），写 `PAY_ORDER` 流水；
    - 竞拍中标单：先把冻结的保证金抵扣货款（冻结余额 −`deposit_deducted`，写 `DEDUCT_DEPOSIT` 流水，保证金 `FROZEN -> DEDUCTED`），再从可用余额扣尾款 `payable_amount`（写 `PAY_ORDER` 流水）；
    - 扣款在事务内用 `SELECT ... FOR UPDATE` 锁住钱包行（校验 `available_balance >= amount` 后再扣减并写流水），余额不足就抛异常，整个事务回滚，订单仍是 `PENDING_PAY`，不会扣成负数；若同一事务涉及双方钱包（如罚没赔付），按 `user_id` 升序加锁防死锁
  - `PUT /user/order/{orderNo}/cancel`（买家取消待支付订单）：`PENDING_PAY -> CANCELLED`，商品和保证金按上面的状态机回退
  - `PUT /user/order/{orderNo}/ship`（卖家发货）：`PAID -> SHIPPED`，记录 `ship_time`，`confirm_expire_time = ship_time + 7 天`
  - `PUT /user/order/{orderNo}/confirm`（买家确认收货）：`SHIPPED -> COMPLETED`，同事务给卖家钱包入账 `total_amount` 并写 `SETTLE_SELLER` 流水

### 4. 限时竞价拍卖核心（保证金冻结 + 出价 + 防偷塔延时）
- **主要类**：`AuctionController`、`AuctionService`、`AuctionSettleOrderStrategy`
- **接口清单**：
  - `POST /user/auction/{itemId}/deposit`：缴纳保证金（`available_balance -= deposit`，`frozen_balance += deposit`，插 `auction_deposit` + 写 `FREEZE_DEPOSIT` 流水，靠 `uk_item_user` 防止同一用户重复交保证金）
  - `POST /user/auction/{itemId}/bid`：竞拍出价（**核心事务**，整个过程在一个事务里，用悲观锁让同一件商品的出价排队处理；加分布式锁后，事务由 `@Transactional` 改为 `TransactionTemplate`，见第三节）：
    1. **锁住商品**：`SELECT * FROM item WHERE id = #{itemId} FOR UPDATE`（MyBatis-Plus 写法：`new LambdaQueryWrapper<Item>().eq(Item::getId, itemId).last("FOR UPDATE")`）。同一件商品的其他出价会停在这一步等待，直到当前事务提交；按主键只锁这一行，其他商品不受影响；
    2. **用 if 校验**，不满足就抛 `BusinessException`：商品是 `AUCTIONING`、当前时间 `< auction_end_time`、不是卖家本人、已缴保证金（`auction_deposit.status = 'FROZEN'`）；出价金额首次 `>= start_price`、之后 `>= current_bid_price + bid_increment`，不够高就提示"当前最高价 X，请至少出价 Y"。这一行已经锁住，读到的一定是最新价格，校验完到更新前不会有人插队；
    3. **防偷塔延时**：若 `Duration.between(now, item.getAuctionEndTime()).compareTo(Duration.ofSeconds(60)) <= 0`，则 `auction_end_time` 加 2 分钟、`extend_count + 1`；
    4. **更新商品**：用 `LambdaUpdateWrapper` 只更新 `current_bid_price`、`current_bidder_id`、`bid_count`（+1）、`auction_end_time`、`extend_count` 这几列；
    5. 插入 `auction_bid` 记录（触发了延时则 `triggered_extension = 1`）。`uk_item_bid_amount (item_id, bid_amount)` 唯一索引在数据库层兜底，同一商品不会出现两条同价出价；
    6. 事务提交，行锁自动释放，下一个排队的出价接着执行。
  - **为什么用悲观锁**：
    - 两人同时出价时，后到的请求会等前一个提交，再按最新价格判断：出价仍然有效就成功，确实不够高才失败（这种失败是拍卖规则要求的）。
    - `@Version` 乐观锁只要版本号变了就失败：两人同时出价 1300 和 1350，后执行的那个即使出价更高、完全有效，也会被拒绝，只能刷新重试。拍卖最后几秒冲突最多，这种误伤会很频繁。
    - 等待时间很短：一次出价只是查一行、改一行、插一行，几毫秒就提交。
    - 同一件商品同时出价的人特别多时，排队的请求会一直占着数据库连接；所以 Redis 改造时加了 Redisson 分布式锁，让请求先在 Redis 里排队。
  - `GET /user/auction/{itemId}/bids`：分页查看出价记录历史（公开接口，出价人只返回脱敏昵称）

### 5. 结拍转单、超时处理（定时扫描版）
- **主要类**：`AuctionScheduleTask`、`OrderTimeoutTask`（`@Scheduled`）
- **结拍**（基础版本每 15 秒扫描一次，接入 RocketMQ 后改为每 5 分钟一次）：扫描 `sale_mode = 2 AND status = 'AUCTIONING' AND auction_end_time <= now` 的商品（命中 `idx_auction_end`），逐个处理：
  - 先用 `SELECT ... FOR UPDATE` 锁住商品行，再检查一遍：已经不是 `AUCTIONING`，或者还没到最新的 `auction_end_time`，就直接跳过。这样即使扫描之后有人在最后一刻出价触发了延时，也不会提前结拍；
  - 无人出价 → `UNSOLD`（流拍），退还所有 `FROZEN` 保证金；
  - 有人出价 → `SOLD`，调用 `AuctionSettleOrderStrategy` 生成中标订单（`depositDeducted = depositAmount`，`payableAmount = currentBidPrice - depositAmount`，`payExpireTime = now + 24 小时`）。中标者的保证金**保持 `FROZEN`**，付尾款时才抵扣；落标者的保证金退还（`FROZEN -> REFUNDED`，写 `UNFREEZE_REFUND` 流水），基础版本同步退还（**后续改造成线程池异步批量退**）
- **超时处理**（基础版本每分钟扫描一次，接入 RocketMQ 后改为每 5 分钟一次；与用户操作并发时，靠订单状态 CAS 保证只有一方成功）：
  1. 待支付超时：`status = 'PENDING_PAY' AND pay_expire_time <= now`（命中 `idx_status_pay_expire`）→ CAS 改为 `CANCELLED`（**后续改由 RocketMQ 延迟消息触发，扫描只做兜底**）：
     - 一口价订单：回滚库存，商品如果是 `SOLD` 则改回 `ON_SALE`；
     - 竞拍中标单：保证金 `FROZEN -> FORFEITED`，中标者冻结余额减去保证金（`FORFEIT_DEPOSIT`），卖家可用余额加上保证金（`COMPENSATE_SELLER`），商品 `SOLD -> UNSOLD`。
  2. 发货超时：`status = 'PAID' AND ship_expire_time <= now`（命中 `idx_status_ship_expire`）→ CAS 改为 `CANCELLED`，把 `total_amount` 全额退给买家（`ORDER_REFUND`）；竞拍单的保证金 `DEDUCTED -> REFUNDED`（保证金付款时已抵扣进 `total_amount`，这笔退款已经包含它）；商品改为 `CLOSED`。
  3. 自动确认收货：`status = 'SHIPPED' AND confirm_expire_time <= now`（命中 `idx_status_confirm_expire`）→ 与买家确认收货走同一段代码：CAS 改为 `COMPLETED`，向卖家结算 `total_amount`（`SETTLE_SELLER`）。
- 以上每个操作都要能安全重试：结拍靠行锁加状态检查，订单 / 保证金靠状态 CAS，保证业务只执行一次；流水的 `(biz_no, biz_type)` 唯一索引兜底防止重复记账。

### 6. 测试与自检方法
- **主流程**：用 Knife4j（`http://localhost:8080/doc.html`）测试注册 → 充值 → 发商品 → 审核 → 交保证金 → 多人竞拍 → 结拍 → 付尾款 → 发货 → 确认收货全流程；另外单独测试两条异常链路：中标后不付尾款（保证金赔付卖家）、付款后卖家不发货（全额退款）；
- **索引**：核心查询 SQL 用 `EXPLAIN` 检查是否命中 `idx_status_mode_create_time`、`idx_auction_end`、`uk_item_bid_amount` 索引；
- **对账**：每个用户的 `SUM(available_change)`、`SUM(frozen_change)` 应与钱包余额一致。

---

## 三、Redis 改造

引入 `spring-boot-starter-data-redis` 与 `redisson-spring-boot-starter`，改造点如下：

| 改造方向 | 改造点 | 解决的问题 / 验证方式 |
| :--- | :--- | :--- |
| 登录与双拦截器 | 登录后返回 UUID 随机 token，登录信息存 Redis Hash，有效期 30 分钟；拆分 `RefreshTokenInterceptor`（`/**` 续期 Redis TTL）+ `LoginInterceptor`（拦截受保护接口） | 解决纯 JWT 无法主动踢下线、无法活跃自动续期问题 |
| 商品详情缓存（穿透/击穿/双写） | 给 `GET /user/item/{id}` 接入 Redis 缓存：空值缓存防穿透、互斥锁防击穿、改价/审核/出价时先更新 DB 再删缓存 | **JMeter 压测对比**：无缓存 vs 有缓存的 RT 与 QPS |
| 全局唯一 ID | 用 Redis `INCR` + 时间戳实现 `RedisIDWorker` 替代 UUID 生成有序递增 `order_no` / `deposit_no` | 保证订单号全局唯一、趋势递增（`order_no`、`deposit_no` 都有唯一索引，按顺序插入能减少 B+Tree 页分裂） |
| 一人一单 & Redisson 分布式锁 | 1. 一口价下单加 `RLock("lock:item:buy:" + itemId + ":" + buyerId)`，防止同一买家并发重复下单；拿到锁后检查该买家对这件商品有没有待支付订单，有就拒绝（付款后可以再买）<br>2. 竞拍出价加 `RLock("lock:auction:bid:" + itemId)`（先拿锁，再用 `TransactionTemplate` 开事务，事务提交后再释放锁）<br>加锁后原有的 `stock > 0` 条件更新和出价的 `FOR UPDATE` 仍然保留，作为数据库层兜底 | **JMeter 500 并发压测**：验证 0 超卖、0 并发撞价 |

---

## 四、异步并发、实时推价与 RocketMQ 演进

### 1. JUC 并发 + WebSocket
1. **WebSocket 实时广播竞价动态**：引入 `spring-boot-starter-websocket`，提供端点 `/ws/auctions/{itemId}`；每次成功出价后实时向房间内所有围观用户推送 `{bidId, itemId, bidCount, currentBidPrice, triggeredExtension, auctionEndTime}`。推送里没有出价人信息，页面收到后再查一次出价记录，拿到脱敏昵称。
2. **自定义线程池异步批量退还落标保证金**：配置有界队列 `ThreadPoolExecutor`（核心线程 4、最大线程 8、队列 200，拒绝策略 `CallerRunsPolicy`）+ `CompletableFuture`，在竞拍结拍事务提交后异步并行退还所有未中标用户的保证金，漏退的由定时任务每 2 分钟补退一次；依赖 `auction_deposit` 状态 CAS + `wallet_ledger` 唯一索引保障重试幂等。

### 2. RocketMQ + Docker Compose
1. **待支付超时自动关单**：一口价下单、竞拍结拍生成中标单后发送 RocketMQ 延迟消息（15 分钟 / 24 小时），消费端校验 `status == PENDING_PAY` 后执行 CAS 关单（一口价恢复库存，竞拍单罚没保证金），替代原来每分钟一次的定时扫描。
2. **动态延时结拍防误关单**：
   - 审核通过开启竞拍时发送一条延迟结拍消息，消息体只有商品 ID，投递时间是 `auction_end_time` 后 1 秒；
   - 发生结拍前 60 秒防偷塔延时后，更新 DB 的 `auction_end_time` 并补发新的延迟消息；
   - 消费端收到消息时**二次回查 DB 最新 `auction_end_time`**：商品已经不是 `AUCTIONING`，或者还没到最新的结拍时间（说明发生过延时，新消息已经补发），就直接丢弃这条旧消息；到点了才执行结拍，结拍时用 `FOR UPDATE` 锁住商品行再检查一遍。
3. **长时间超时继续用定时扫描**：发货超时（72 小时）和自动确认收货（7 天）晚几分钟处理没有影响，不需要延迟消息准点触发，保留基础版本的定时扫描（走 `idx_status_ship_expire` / `idx_status_confirm_expire` 索引），改为每 5 分钟一次。结拍和关单的定时扫描也保留，作为消息发送失败或丢失时的兜底。
4. **容器编排**：用 `docker-compose.deploy.yml` 一键拉起 MySQL + Redis + RocketMQ + 后端 + 前端（Nginx）；`docker-compose.yml` 只启动 RocketMQ，供本地开发用。

---

## 五、JMeter 压测记录

| 压测场景 | 并发线程数 | 优化前 QPS / 平均 RT | 优化后 QPS / 平均 RT | 数据一致性结果 |
| :--- | :--- | :--- | :--- | :--- |
| 热门商品详情查询（无缓存 vs Redis） | 200 | 19,156 / 10ms（P99 60ms） | 28,418 / 6ms（P99 13ms） | 0 异常，缓存穿透/击穿防护生效（20s 56.8w 请求零 DB 读压） |
| 一口价高并发抢购同一商品 | 500 | 纯 MySQL 锁直击连接池（未测基线） | 601 / 582ms（P99 815ms） | 0 超卖，100 库存精确归 0，100 不重复买家单号连续递增（另验单买家 100 并发一人一单仅成 1 单） |
| 同一竞拍品高并发同时出价 | 500 | 纯 MySQL FOR UPDATE 排队（未测基线） | Redisson 锁 + FOR UPDATE 通过 | 0 同价撞单，item.bid_count 与 auction_bid 完全一致，价格严格单调递增（违例 = 0） |
