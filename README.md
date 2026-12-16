# 二手好物交易与限时竞价拍卖平台（secondhand-auction）

> 基于 **JDK 21 + Spring Boot 3 + MyBatis-Plus + MySQL 8** 构建，采用与苍穹外卖一致的 **Maven 三模块结构（`auction-common` / `auction-pojo` / `auction-server`）**，逐步演进接入 **Redis / Redisson、WebSocket、JUC 线程池、RocketMQ 与 Docker Compose** 的纯后端实战项目。

## 1. 核心业务与技术亮点

- **C2C 买/卖合一与双端分层**：普通用户（`USER`）在用户端 `/user/**` 既是买家也是卖家；平台管理员（`ADMIN`）在管理端 `/admin/**` 统一负责分类管理、商品审核、账号管理与全平台监管。
- **双交易模式统一底座**：基于**策略模式**统一「一口价直卖」与「限时竞价拍卖」，共用统一交易订单状态机与模拟账务体系。
- **高并发防超卖与防撞价（第 4 周落地）**：结合 **Redisson 分布式锁 + MyBatis-Plus `@Version` 乐观锁** 防止一口价超卖与竞拍并发出同价；基于 **Redis 缓存** 扛住热点商品查询。
- **防偷塔动态延时与 RocketMQ 动态结拍（第 3 → 第 6 周演进）**：结拍前 60 秒有新出价自动延时 2 分钟；消费延迟结拍消息时二次校验最新 `auction_end_time` + 状态机 CAS 幂等防误关单。
- **资金账务安全与多线程异步批量退款（第 3 → 第 5 周演进）**：可用余额 / 冻结保证金分离，不可变资金流水表通过 `(biz_no, biz_type)` 唯一索引防重；结拍后基于自定义 `ThreadPoolExecutor + CompletableFuture` 异步批量退还落标保证金。
- **手写轻量 RBAC 与 AOP 操作审计**：统一 `JwtAuthInterceptor` + `UserContext (ThreadLocal)` + `@RequireRole(UserRole.ADMIN)` + `@AuditLog` 实现用户端与管理端权限隔离及操作日志落库。

## 2. 多模块工程结构

```text
secondhand-auction/                      # Maven 父工程（统一版本管理）
├── docs/                                # 离线 YApi 风格 HTML 接口文档（用户端 + 管理端）
├── sql/                                 # schema.sql（全量建表+测试数据）与 migrate_v2.sql
├── auction-common/                      # 公共模块（常量/上下文/枚举/异常/配置属性/统一响应/工具）
│   └── src/main/java/com/auction/
│       ├── constant/                    # AuthConstants
│       ├── context/                     # LoginUser、UserContext
│       ├── enumeration/                 # UserRole、ItemStatus、OrderStatus、SaleMode、DepositStatus、LedgerBizType、ResultCode
│       ├── exception/                   # BusinessException
│       ├── properties/                  # AliOssProperties、JwtProperties
│       ├── result/                      # Result、PageResult
│       └── utils/                       # AliOssUtil、JwtUtil
├── auction-pojo/                        # 数据模型模块（9 张表实体 + DTO + VO）
│   └── src/main/java/com/auction/
│       ├── dto/                         # 请求参数 DTO（按接口文档逐步编写）
│       ├── entity/                      # 9 张核心表实体类（含独立 Category 表，时间字段统一 *_time）
│       └── vo/                          # 响应视图 VO（按接口文档逐步编写）
└── auction-server/                      # 核心业务启动模块
    └── src/main/java/com/auction/
        ├── annotation/                  # @RequireRole、@AuditLog
        ├── aspect/                      # RoleCheckAspect、AuditLogAspect
        ├── config/                      # WebMvcConfig、OssConfiguration、MyBatisPlusConfig、Knife4jConfig、MetaObjectHandlerConfig
        ├── controller/
        │   ├── admin/                   # 管理端接口（/admin/**）
        │   ├── user/                    # 用户端接口（/user/**，买+卖合一，含阿里云 OSS 上传）
        │   └── common/                  # 通用健康检查（/common/health）
        ├── handler/                     # GlobalExceptionHandler
        ├── interceptor/                 # JwtAuthInterceptor（统一拦截器）
        ├── mapper/                      # 9 个 MyBatis-Plus Mapper
        ├── service/
        │   ├── impl/                    # Service 实现类
        │   └── strategy/                # TradeOrderStrategy（策略模式骨架）
        ├── task/                        # 定时任务目录
        └── SecondhandAuctionApplication.java
```

## 3. 快速启动

### 步骤 1：初始化 MySQL 数据库
确保本机 MySQL 8 已启动，执行建表与测试数据脚本（9 张核心表，含初始分类、测试账号与示例商品）：

```bash
mysql -u root -p < sql/schema.sql
```

初始测试账号（密码统一为 `123456`）：
- `admin`（平台管理员 `ADMIN`，统一负责审核与后台管理）
- `seller01` / `buyer01` / `buyer02`（普通用户 `USER`，买/卖合一，初始钱包均已预置余额）

### 步骤 2：配置本地敏感信息（不提交到 GitHub）
```bash
cp auction-server/src/main/resources/application-local.yml.example auction-server/src/main/resources/application-local.yml
```
打开 `auction-server/src/main/resources/application-local.yml` 填入本机 MySQL 密码与阿里云 OSS 参数（仅用户端上传图片使用）。

### 步骤 3：启动后端与 Nginx 反向代理联调
```bash
# 仅需在 IDEA 启动后端（端口 8080），或在命令行运行：
mvn -pl auction-server -am spring-boot:run
```
- **前端直连地址（Nginx 反向代理，免敲终端命令）**：直接浏览器打开 `http://localhost:8888`（配置文件见 `nginx/auction.conf`，已挂载到本机 Homebrew Nginx `/opt/homebrew/etc/nginx/servers/auction.conf`，静态托管 `frontend/dist` 并将 `/api/**` 反向代理至 `127.0.0.1:8080`，与苍穹外卖的 80 端口互不冲突）。
- 如以后改了前端 Vue 源码，在 `frontend/` 下执行一次 `npm run build` 刷新即可生效（或开发调试时用 `npm run dev` 访问 `5173`）。
- 健康检查：`GET http://localhost:8080/common/health`
- Knife4j 接口文档：`http://localhost:8080/doc.html`（已按「用户端接口 / 管理端接口 / 通用接口」分组）
- 离线接口设计文档：`docs/二手交易拍卖平台-用户端接口.html`、`docs/二手交易拍卖平台-管理端接口.html`

## 4. 详细开发路线图

见 [DESIGN.md](./DESIGN.md)，包含状态机流转、第 3–6 周逐周编码清单、Redis / Redisson 改造指南及 JMeter 压测模板。
