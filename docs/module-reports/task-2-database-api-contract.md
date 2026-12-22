# Task 2 数据库迁移、API 契约与环境配置

## 交付范围

V1 创建 `sys_department`、`sys_user`、`sys_role`、`sys_permission`、`sys_user_role` 和 `sys_role_permission`。关系表使用联合主键，外键采用限制删除行为。账号、角色编码和权限编码分别唯一。账号比较遵循 MySQL 的 `utf8mb4_0900_ai_ci` 排序规则。用户包含可空部门、启用状态和微秒审计时间，更新会维护 `updated_at`。

`password_hash` 的 SQL CHECK 校验 60 字符 BCrypt 存储格式，拒绝明显明文。实际编码、成本策略和密码验证由 Task 3 的 BCryptPasswordEncoder 实现。数据库格式检查无法证明内容确由密码编码器生成。

正常 `/api/` JSON 与文本响应由 advice 包装为 `ApiResponse<T>(code, message, data, traceId)`。错误使用相同四个字段，`data` 为 null。字符串 `code` 是当前模块选择的稳定接口编码。保持 Task 1 的健康检查兼容例外，`GET /api/v1/health` 继续返回 `{"status":"UP"}`。

| HTTP | code | 场景 |
| --- | --- | --- |
| 200 | OK | 普通成功响应 |
| 400 | VALIDATION_ERROR | DTO 或约束校验失败 |
| 400 | INVALID_REQUEST | JSON 格式错误、400 业务状态 |
| 401 | UNAUTHENTICATED | 未认证、Basic 凭证失败、认证异常 |
| 403 | ACCESS_DENIED | 方法权限拒绝、安全过滤器拒绝 |
| 404 | NOT_FOUND | 无资源、404 业务状态 |
| 409 | CONFLICT | 409 业务状态 |
| 405 等 MVC 客户端状态 | REQUEST_REJECTED | 保留 HTTP 状态并使用固定消息 |
| 500 | INTERNAL_ERROR | 意外异常、不支持的业务状态 |

业务可抛出 `ResponseStatusException` 表达 400、401、403、404、409。异常 reason、SQL、提交值和内部堆栈均不进入响应。500 仅返回固定消息 `Internal server error`，应用日志仅记录异常类型，MDC 记录 traceId。

请求可携带 `X-Trace-Id`，合法格式为 `[A-Za-z0-9][A-Za-z0-9._-]{0,63}`，其他情况生成 UUID。响应头、响应体及请求日志使用同一个值，请求结束清除 MDC。

## 配置与启动

默认使用 `local` profile，DataSource 和 Flyway 正常自动配置。仅测试资源中的 `test` profile 禁用数据库自动配置，迁移测试与本地配置集成测试仍连接真实 MySQL。移除了应用类的全局数据库排除项和测试 placeholder Key。

`.env.example` 包含示例地址与空凭证。Spring Boot 从进程环境读取变量，`.env` 文件需要由开发者自己的启动工具导入。配置项包括 MySQL、Redis、Milvus、文件根目录以及独立的 DeepSeek 和 Embedding 连接参数。

`AI_CHAT_PROVIDER` 和 `AI_EMBEDDING_PROVIDER` 默认 `none`。显式设为 `openai` 并提供相应 Base URL、Key、模型名后才创建兼容客户端。图像、语音和审核客户端禁用。集成测试确认默认情况下六类 OpenAI 模型 Bean 均不存在。本模块未调用模型服务。

账号登录、JWT 和数据库角色加载属于 Task 3。当前保留 Spring Security Basic 开发认证，Spring 会生成临时开发密码。V1 不创建默认业务用户或角色种子。

## 真实 MySQL 测试复现

环境为 Windows、Java 17.0.12、Maven 3.8.8、原生 MySQL 8.0.40。Docker daemon 不可用。测试脚本直接调用已有 `D:\Mysql Install\bin\mysqld.exe`，新建专用 datadir，使用 `--no-defaults`、localhost 13316、禁用 mysqlx。脚本不注册服务。停止时核对 PID、可执行文件、datadir 与端口。

在仓库根目录的同一个 PowerShell 会话执行下列命令。

```powershell
& .\scripts\test-mysql.ps1 -Action Start
$env:MAVEN_OPTS='-Djava.io.tmpdir=D:/archive-rag-mysql-test/tmp'
$env:AI_CHAT_PROVIDER='none'
$env:AI_EMBEDDING_PROVIDER='none'
try {
    mvn -B -f backend/pom.xml `
        '-Dmaven.repo.local=D:/maven/repository' `
        '-Djava.io.tmpdir=D:/archive-rag-mysql-test/tmp' clean verify
    if ($LASTEXITCODE -ne 0) { throw 'Backend verification failed' }
} finally {
    & .\scripts\test-mysql.ps1 -Action Stop
}
```

脚本设置 `TEMP`、`TMP`、`MYSQL_TEST_URL`、`MYSQL_TEST_USER` 和 `MYSQL_TEST_PASSWORD`。专用测试实例使用空密码 root，仅监听 localhost，供创建和删除随机 `archive_test_<UUID>` schema。每个集成测试在 finally 删除自己的 schema。默认目录为 `D:\archive-rag-mysql-test`，可通过 `-WorkRoot` 指定新的 D 盘目录。端口与安装目录分别通过 `-Port`、`-MySqlHome` 配置。启动与停止必须使用同一组参数。

数据库测试没有 skip 分支，缺少 `MYSQL_TEST_URL` 会明确失败。后续任务可复用脚本、环境变量与随机 schema 方案。已有 datadir 缺少专用标记、端口占用或停止目标不匹配时脚本报错，保留诊断文件。

## RED 与 GREEN 实测

迁移测试先写，执行 `mvn '-Dmaven.repo.local=D:/maven/repository' '-Dtest=DatabaseMigrationTest' test`，当时 V1 尚不存在，得到 1 个失败、0 个错误、0 个跳过，断言为期望迁移 1 次、实际 0 次。

HTTP 契约先写，执行 `mvn -B -f backend/pom.xml '-Dmaven.repo.local=D:/maven/repository' '-Dtest=ApiContractTest' test`，确认 7 个失败、0 个错误、0 个跳过。覆盖缺失响应包装、校验错误、401、403、意外异常和 traceId。首份草稿对未处理异常产生测试错误，改为 assertDoesNotThrow 后重新运行并记录上述 RED。

完成实现后首轮 focused GREEN 为 9 个测试全部通过。随后补充业务状态、文本包装、真实 local profile 启动、MySQL 约束错误码和配置回归覆盖。缺失数据库环境变量的反向验证为 1 个失败、0 个错误、0 个跳过。

最终执行上面的 `clean verify` 命令，使用脚本新建的 MySQL datadir，结果如下。

| 测试类 | 数量 | 失败 | 错误 | 跳过 |
| --- | --- | --- | --- | --- |
| ArchiveApplicationTest | 1 | 0 | 0 | 0 |
| ApiContractTest | 19 | 0 | 0 | 0 |
| DatabaseMigrationTest | 1 | 0 | 0 | 0 |
| LocalConfigurationTest | 1 | 0 | 0 | 0 |
| 合计 | 22 | 0 | 0 | 0 |

构建输出为 `BUILD SUCCESS`，耗时 42.076 秒，完成时间为本机日志的 `2026-12-23T05:46:55+08:00`。Flyway 首次迁移、重复迁移与 validate 均通过。约束测试检查 MySQL 错误码 1062、1451、1452、3819，覆盖唯一键、外键限制和 CHECK。local 集成测试以正常自动配置启动临时 HTTP 服务器与连接池，确认 Flyway 到达 V1 后关闭上下文。

## 覆盖率与证据

JaCoCo 0.8.12 对全部 8 个生产类统计，未配置排除项。Maven verify 阶段执行 `jacoco:check`，LINE 与 BRANCH 的最低比例均为 0.80。

| 指标 | 覆盖 | 未覆盖 | 比例 |
| --- | --- | --- | --- |
| LINE | 78 | 4 | 95.12% |
| BRANCH | 22 | 1 | 95.65% |

报告位于 `backend/target/site/jacoco/index.html` 和 `jacoco.xml`。未覆盖内容包括 main 直接入口、响应序列化失败的 catch，以及 MVC 内部异常的一个 5xx 分支。500 固定消息和敏感内容隔离通过真实 MVC 请求验证。

原始证据保留在 D 盘。

- `D:\archive-rag-task2\red-migration.log`
- `D:\archive-rag-task2\red-api-confirmed.log`
- `D:\archive-rag-task2\green-focused.log`
- `D:\archive-rag-task2\green-extended.log`
- `D:\archive-rag-task2\green-security-migration.log`
- `D:\archive-rag-task2\red-missing-env.log`
- `D:\archive-rag-task2\full-verify.log`
- `D:\archive-rag-task2\script-start.log`、`script-stop.log`、`script-restart.log`、`final-stop.log`
- `D:\archive-rag-task2\fixture-cleanup.log`

最终 schema 检查无残留 `archive_test_%`，专用 MySQL 已停止，13316 无监听。两个测试 datadir `D:\archive-rag-task2\mysql` 与 `D:\archive-rag-mysql-test\mysql` 及诊断日志保留供审查。已有 MYSQL80 服务与其数据库未操作。

## 当前限制

Redis、Milvus 的网络连通性和模型服务商调用留待相应模块。运行环境仍输出继承依赖的 commons-logging 提示、JVM CDS 提示及 Spring 的开发认证提示。后续迁移应新增 V2 等文件，已应用的 V1 保持校验和稳定。
