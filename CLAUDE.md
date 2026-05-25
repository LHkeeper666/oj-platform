# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## 构建与运行

```bash
# 启动基础设施（MySQL、Redis、RabbitMQ、MinIO）
cd docker-env && docker-compose up -d

# 构建并运行（默认使用 dev profile）
mvn spring-boot:run

# 运行所有测试
mvn test

# 运行单个测试类
mvn test -Dtest=SubmissionServiceTest

# 打包 JAR
mvn package -DskipTests
```

## 架构概览

Online Judge 在线判题平台 — Spring Boot 3.2.5、Java 17、Maven 单模块项目。包路径：`com.oj.platform`。

### 模块布局（按功能域划分）

每个 `module/` 下的子模块遵循相同的分层结构：
- **`controller/`** — REST 接口，接收和校验请求
- **`service/`** — 业务逻辑，继承 MyBatis-Plus 的 `ServiceImpl<Mapper, Entity>`
- **`mapper/`** — MyBatis-Plus 的 `BaseMapper` 接口
- **`entity/`** — 数据库实体类（自动下划线转驼峰映射）
- **`dto/`** — 请求/响应 DTO

共六个模块：`user`（用户）、`problem`（题目）、`submission`（提交）、`contest`（比赛）、`training`（训练）、`judge`（判题）。

### 请求处理流程

```
Controller → Service (ServiceImpl) → Mapper (BaseMapper)
     ↓
拦截器链：LoginInterceptor（JWT 认证）→ RoleInterceptor（@RequireRole 鉴权）
     ↓
GlobalExceptionHandler 统一捕获 BusinessException 和参数校验异常
     ↓
Result<T> / PageResult<T> → JSON 响应（null 字段不序列化）
```

### 认证与鉴权

- **LoginInterceptor**：对所有 `/api/**` 请求校验 `Authorization: Bearer <token>`。从 JWT 中解析出 `userId`、`username`、`role` 并存入 request attribute。标注 `@NoAuth`（类或方法级别）的接口跳过此检查。
- **RoleInterceptor**：检查方法上的 `@RequireRole("ADMIN")` 注解，从 request attribute 读取 role 进行匹配。
- `UserContext`（静态工具类）通过 `RequestContextHolder` 读取当前请求中的用户信息。
- JWT 通过 `application.yml` 中的 `jwt.secret` 和 `jwt.expiration` 配置。

### 判题系统（异步代码执行）

```
SubmissionService.submit()
  → 保存提交记录（verdict=PENDING）
  → 发送到 RabbitMQ（judge.queue）
  → JudgeConsumer.onJudgeTask()
      → 从 MinIO 读取测试用例文件
      → SandboxService.execute()
          → 创建 Docker 容器（network=none, readonly rootfs, CPU/内存限制）
          → 执行 shell 脚本，编译并运行代码，逐个用例对比输出
          → 解析 .actual vs .expected + 退出码 → 每个用例的判题结果
      → 更新提交记录（verdict, time, memory, judge_detail JSON）
```

**判题结果（verdict）**: AC（通过）、WA（答案错误）、TLE（超时）、MLE（超内存）、RE（运行错误）、CE（编译错误）、SE（系统错误）、PENDING（等待中）。
**支持的编程语言**: JAVA、PYTHON、CPP、C。

### 基础设施（docker-compose）

| 服务      | 端口  | 用途             |
|-----------|-------|------------------|
| MySQL 8   | 3306  | 主数据库         |
| Redis 7   | 6379  | 缓存/会话        |
| RabbitMQ  | 5672  | 判题任务消息队列 |
| MinIO     | 9000  | 测试用例文件存储 |

数据库表结构在 MySQL 容器首次启动时通过 `src/main/resources/db/init.sql` 自动创建。

### 配置说明

- `application.yml` — 通用配置（服务端口、MyBatis-Plus、JWT、Knife4j、判题默认参数）
- `application-dev.yml` — 开发环境的数据源/Redis/RabbitMQ/MinIO 连接信息（账号密码与 docker-compose 一致）
- MyBatis-Plus 启用了逻辑删除（`deleted` 字段 = 1）、自动填充 `createdAt`/`updatedAt`、主键自增。

### API 文档

集成 Knife4j（OpenAPI 3 的中文 UI），启动后访问 `http://localhost:8080/doc.html`。
