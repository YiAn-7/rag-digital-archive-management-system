# Task 10 技术报告：故障降级、并发与本机发布

## 实现内容

- RAG 的 Embedding 或 Milvus 调用失败、返回无效向量/响应时返回统一 503，不把基础设施错误伪装成“没有证据”；供应商异常详情不进入错误响应。
- 修正默认 profile 分组：无显式指定时启用 `local,auth`，使 `MYSQL_URL` 等本机变量正常生效。
- 新增 `ProviderFailureTest` 覆盖 Redis 缓存回退、Embedding/Milvus 错误响应和聊天服务未配置；已有客户端测试覆盖 DeepSeek 超时/服务错误重试，已有索引 worker 测试覆盖索引失败留待管理员重试。
- 新增 JMeter 20 用户场景，默认只压登录和档案目录，RAG 请求默认关闭；新增本机烟测脚本。
- 补充数据库、API、本机部署、测试记录模板和答辩演示步骤。项目内所有新增说明使用中文。

## 测试结果

- 后端 `mvn verify`：166 项测试通过，0 失败/错误/跳过；JaCoCo 行覆盖率 97.12%、分支覆盖率 87.48%，门槛通过。
- 前端 `pnpm test:coverage`：17 个测试文件、48 项通过；语句/行 100%、分支 93.85%、函数 91.3%。`pnpm build` 通过；构建提示入口 JS chunk 大于 500 KB，属于待优化提醒。
- `scripts/smoke-test.ps1`：健康检查、管理员登录、身份、档案目录、统计共 5 项通过。
- JMeter 5.6.3 运行于隔离 schema `archive_rag_task10_demo`：预置 20 个独立合成员工账号，20 线程、每线程 5 轮，共 120 个 HTTP 样本，错误率 0%，总吞吐 6.31 req/s；整体 P50 11 ms、P95 73 ms、P99 608.91 ms；档案目录 100 次样本，P50 10 ms、P95 19.95 ms、P99 611.31 ms。登录 20 次样本，P50 69.5 ms、P95 560.55 ms、P99 586 ms。尾部时延较高，主要来自空演示 schema 的冷查询/连接竞争；样本少，不能视为稳定容量结论。场景未启用借阅申请或 RAG，因此这些数字只代表本机登录和目录接口，不代表在线模型时延或完整业务混合场景性能。
- JMeter 原始结果与 HTML 图表保存在本机 `output/`（被 `.gitignore` 忽略，避免提交大体积生成物）。

## 环境与限制

- Windows、本机 Java 17.0.12、MySQL 8.0；JMeter 5.6.3。JMeter 使用 20 秒 ramp-up，循环 5 次。机器 CPU/内存没有在测试中采样，数据库为新建空演示 schema，20 个员工账号由 `scripts/load-test/seed-concurrency-users.sql` 准备。
- Redis 与 Milvus 本机端口未运行，百炼/聊天 Key 未配置。Redis 故障使用自动化模拟；未测真实 Milvus/Redis 服务故障，也未测线上 RAG 并发与供应商限流。
- 本地进程使用专用隔离数据库和非仓库签名值；测试后已停止。JMeter 账号 `load.employee.01` 至 `load.employee.20` 由 SQL 脚本从演示员工 BCrypt 哈希复制，初始密码均为公开演示密码 `password`，仅可用于隔离本机测试。

## 运行入口

- 依赖：`docker compose -f deploy/compose.yaml up -d`
- 后端：`cd backend; mvn spring-boot:run`
- 前端：`cd frontend; pnpm dev`
- 烟测：`scripts/smoke-test.ps1`
- 压测步骤：`scripts/load-test/README.md`
- 数据库/API/答辩说明：`docs/database-design.md`、`docs/api-overview.md`、`docs/local-deployment.md`、`docs/demo-script.md`

## 复核

独立复核指出并推动修正了登录时提前发送令牌导致 401、JMeter 登录请求体硬编码、缺少可选借阅申请采样器三项问题。最终 JMX 登录请求用 CSV 的 20 个不同账号，登录后的业务请求才携带令牌；借阅采样器可用参数启用。最终默认场景重跑 120 个请求，0 错误。借阅与 RAG 因演示库没有已发布授权档案且在线模型未配置，保持关闭并明确记为未测。
