# 二手好物交易与限时竞价拍卖平台（secondhand-auction）

> 基于 **JDK 21 + Spring Boot 3.3 + MyBatis-Plus + MySQL 8 + Redis / Redisson + RocketMQ 5.x + WebSocket + Vue 3** 构建的二手交易与限时竞价拍卖实战项目。采用 Maven 三模块分层结构（`auction-common` / `auction-pojo` / `auction-server`），完整覆盖从单机 MVP 到高并发缓存、分布式锁、异步线程池、实时推价与消息队列延迟调度的架构演进。

---

## 1. 技术栈

| 层次 | 技术选型 |
| :--- | :--- |
| 后端框架 | JDK 21、Spring Boot 3.3.6、MyBatis-Plus 3.5.9、Knife4j (OpenAPI 3)、Hutool |
| 数据存储与缓存 | MySQL 8、Redis（StringRedisTemplate + Lua）、Redisson 3.36.0 |
| 异步与实时通信 | RocketMQ 5.3.1（时间轮任意时间延迟消息）、JUC 自定义 `ThreadPoolExecutor` + `CompletableFuture`、Jakarta WebSocket |
| 前端与代理 | Vue 3 + Vite（`frontend/`）、Nginx 反向代理（HTTP + WebSocket） |
| 基础设施与压测 | Docker Compose（RocketMQ NameServer / Broker / Dashboard）、阿里云 OSS、JMeter |

---

## 2. 核心业务与架构亮点

- **C2C 买/卖合一与 Redis 双拦截器 RBAC**：普通用户（`USER`）在 `/user/**` 既是买家也是卖家，平台管理员（`ADMIN`）在 `/admin/**` 统一负责分类管理、商品审核、账号管控与全局监管。通过 `RefreshTokenInterceptor`（`/**` 活跃续期）+ `LoginInterceptor` 配合 Redis Hash 会话实现可主动踢下线/登出失效的认证体系，结合 `UserContext (ThreadLocal)` + `@RequireRole` + `@AuditLog` 完成权限隔离与操作审计落库。
- **策略模式统一双交易底座**：基于 `TradeOrderStrategy`（`FixedPriceOrderStrategy` / `AuctionSettleOrderStrategy`）统一「一口价直卖」与「限时竞价拍卖」，共用统一交易订单状态机，所有核心状态流转均通过前置状态条件更新（CAS）保证幂等。
- **高并发防超卖、防撞价与热点缓存**：
  - **一口价下单**：Redisson 分布式锁（`lock:item:buy:{itemId}:{buyerId}`）防「一人一单」并发重复下单，MySQL `UPDATE ... WHERE stock > 0` 原子 CAS 兜底防超卖；
  - **竞拍出价**：Redisson 分布式锁（`lock:auction:bid:{itemId}`，严格遵循**先加锁再开事务，事务提交后再释放锁**）+ MySQL `SELECT ... FOR UPDATE` 悲观锁按最新价排队校验 + `(item_id, bid_amount)` 唯一索引兜底防同价撞单；
  - **全局有序 ID**：基于 Redis `INCR` + 时间戳的 `RedisIDWorker` 生成全局唯一且趋势递增的订单号与保证金单号；
  - **热点详情缓存**：封装 `CacheClient` 实现商品详情缓存，空值缓存防穿透、UUID 互斥锁 + Lua 脚本原子释放防击穿、事务提交后删缓存（`deleteAfterCommit`）保障缓存一致性。
- **WebSocket 实时推价 + 自定义线程池异步退款与幂等补偿**：
  - WebSocket 端点 `/ws/auctions/{itemId}` 按商品维护围观房间，出价事务提交并释放分布式锁后向房间内所有用户实时推送最新最高价、出价次数与延时后的结拍倒计时；
  - 模拟钱包采用「可用余额 / 冻结余额」双账户分离，所有资金变动均同步写入 `wallet_ledger` 并通过 `(biz_no, biz_type)` 唯一索引防重复记账，涉及双钱包变更（如保证金罚没赔付）按 `user_id` 升序加锁防死锁；
  - 结拍、卖家关闭或管理员强下架退还保证金，通过 `TransactionSynchronization.afterCommit` 触发自定义有界队列线程池 `ThreadPoolExecutor`（`refund-pool-*`，`core=4, max=8, queue=200, CallerRunsPolicy`）+ `CompletableFuture` 并行退款，配合每 2 分钟幂等定时补偿任务兜底防异常漏退。
- **RocketMQ 5.x 延迟消息与「动态延时结拍」防误关单**：
  - **待支付超时自动关单**：一口价订单（15 分钟）与竞拍中标单（24 小时）在入库事务提交后，通过 `MqMessageProducer` 发送基于 RocketMQ 5.x 时间轮的任意时间延迟消息（`syncSendDeliverTimeMills`），由 `OrderTimeoutConsumer` 到点精准触发幂等 CAS 关单（恢复库存或罚没保证金）；
  - **竞拍防偷塔动态延时结拍**：审核通过开启竞拍时发送初始结拍延迟消息；最后 60 秒有新出价触发防偷塔延时（+2 分钟）时，在释放锁后补发新时间的延迟消息；`AuctionSettleConsumer` 收到消息时回查数据库最新 `auction_end_time`，延时前的旧消息安全丢弃，新消息到点结合 `FOR UPDATE` 二次校验精准结拍；
  - **双保险分层兜底**：72h 未发货退款、7 天自动确认收货及 MQ 异常补偿保留每 5 分钟的 `@Scheduled` 索引扫描，兼顾秒级实时性与最终一致性。

---

## 3. JMeter 压测数据

| 压测场景 | 并发线程数 | 优化前 QPS / 平均 RT | 优化后 QPS / 平均 RT | 数据一致性验证结果 |
| :--- | :--- | :--- | :--- | :--- |
| 热门商品详情查询（无缓存 vs Redis） | 200 | 19,156 / 10ms（P99 60ms） | **28,418 / 6ms（P99 13ms）** | 0 异常，缓存穿透/击穿防护生效（20s 56.8w 请求零 DB 读压） |
| 一口价高并发抢购同一商品 | 500 | 纯 MySQL 锁直击连接池 | **601 / 582ms（P99 815ms）** | 0 超卖，100 库存精确归 0，100 买家单号有序递增；单买家 100 并发一人一单仅成 1 单 |
| 同一竞拍品高并发同时出价 | 500 | 纯 MySQL `FOR UPDATE` 排队 | **Redisson 锁 + `FOR UPDATE` 全通过** | 0 同价撞单，`item.bid_count` 与 `auction_bid` 完全一致，出价严格单调递增 |

---

## 4. 多模块工程结构

```text
secondhand-auction/                      # Maven 父工程（统一依赖与插件版本管理）
├── docker-compose.yml                   # 一键编排 RocketMQ 5.3.1 NameServer / Broker / Dashboard
├── docker/rocketmq/broker.conf          # Broker 配置（开启时间轮 timerWheelEnable，支持 7 天精确延迟）
├── docs/                                # 离线 YApi 风格 HTML 接口文档（用户端 + 管理端）
├── frontend/                            # Vue 3 + Vite 前后端联调页面（含 WebSocket 实时竞拍）
├── nginx/auction.conf                   # Nginx 反向代理配置（静态资源 + /api/ + /ws/）
├── sql/                                 # schema.sql（全量建表+测试数据）与 migrate_v2/v3 升级脚本
├── auction-common/                      # 公共模块（常量/上下文/枚举/异常/配置属性/统一响应/工具）
│   └── src/main/java/com/auction/
│       ├── constant/                    # AuthConstants、RedisConstants、MqConstants、MessageConstants 等
│       ├── context/                     # LoginUser、UserContext
│       ├── enumeration/                 # UserRole、ItemStatus、OrderStatus、SaleMode、DepositStatus、LedgerBizType 等
│       ├── exception/                   # BusinessException
│       ├── properties/                  # AliOssProperties、JwtProperties
│       ├── result/                      # Result、PageResult
│       └── utils/                       # RedisIDWorker、AliOssUtil、JwtUtil
├── auction-pojo/                        # 数据模型模块（9 张表实体 + DTO + VO）
│   └── src/main/java/com/auction/
│       ├── dto/                         # 请求参数 DTO
│       ├── entity/                      # 9 张核心表实体类
│       └── vo/                          # 响应视图 VO
└── auction-server/                      # 核心业务启动模块
    └── src/main/java/com/auction/
        ├── annotation/                  # @RequireRole、@AuditLog
        ├── aspect/                      # RoleCheckAspect、AuditLogAspect
        ├── cache/                       # CacheClient（穿透/击穿防护 + afterCommit 删缓存）
        ├── config/                      # WebMvcConfig、ThreadPoolConfig、WebSocketConfig、MyBatisPlusConfig、OssConfiguration、Knife4jConfig
        ├── controller/                  # user/、admin/、common/ 三端接口控制器
        ├── handler/                     # GlobalExceptionHandler
        ├── interceptor/                 # RefreshTokenInterceptor + LoginInterceptor（双拦截器）
        ├── mapper/                      # 9 个 MyBatis-Plus Mapper
        ├── mq/                          # MqMessageProducer、OrderTimeoutConsumer、AuctionSettleConsumer
        ├── service/                     # 业务 Service 与 TradeOrderStrategy 策略实现
        ├── task/                        # OrderTimeoutTask、AuctionScheduleTask（兜底扫描 + 退款补偿）
        ├── websocket/                   # AuctionWebSocket（/ws/auctions/{itemId} 实时推价）
        └── SecondhandAuctionApplication.java
```

---

## 5. 快速启动

### 环境依赖
- JDK 21、Maven 3.9+
- MySQL 8、Redis
- Docker & Docker Compose（用于一键启动 RocketMQ 5.3.1 与控制台）

### 步骤 1：初始化 MySQL 数据库
确保本机 MySQL 8 已启动，执行建表与测试数据脚本（9 张核心表，含初始分类、测试账号与示例商品）：

```bash
mysql -u root -p < sql/schema.sql
```

初始测试账号（密码统一为 `123456`）：
- `admin`（平台管理员 `ADMIN`，统一负责审核与后台管理）
- `seller01` / `buyer01` / `buyer02`（普通用户 `USER`，买/卖合一，初始钱包均已预置余额）

### 步骤 2：启动 RocketMQ 5.x 与 Dashboard
```bash
docker compose up -d
```
启动后可访问 RocketMQ 控制台 `http://localhost:8180` 确认 `broker-a`（`127.0.0.1:10911`）在线，并可按订单号 / 商品 ID（Message Key）实时追踪延迟消息。

### 步骤 3：配置本地敏感信息（不提交到 GitHub）
```bash
cp auction-server/src/main/resources/application-local.yml.example auction-server/src/main/resources/application-local.yml
```
编辑 `auction-server/src/main/resources/application-local.yml`，填入本机 MySQL、Redis、JWT 密钥与阿里云 OSS 参数（OSS 仅上传商品图片时使用）。

### 步骤 4：启动后端与前端联调
```bash
# 在 IDEA 启动 SecondhandAuctionApplication，或命令行运行：
mvn -pl auction-server -am spring-boot:run
```
- **前端访问地址（Nginx 反向代理）**：`http://localhost:8888`（配置文件见 `nginx/auction.conf`，同时代理 `/api/` 与 `/ws/` 到 `127.0.0.1:8080`）；修改前端代码后在 `frontend/` 下执行 `npm run build`（或 `npm run dev` 访问 `5173`）。
- **Knife4j 接口文档**：`http://localhost:8080/doc.html`（已按「用户端 / 管理端 / 通用接口」分组）。
- **健康检查**：`GET http://localhost:8080/common/health`。

---

## 6. 详细设计文档

- 架构设计与第 3–6 周演进记录：[DESIGN.md](./DESIGN.md)（包含商品 / 订单 / 保证金状态机、资金流水记账与对账规则、核心 SQL 与并发设计取舍）
- 离线接口文档：`docs/二手交易拍卖平台-用户端接口.html`、`docs/二手交易拍卖平台-管理端接口.html`
