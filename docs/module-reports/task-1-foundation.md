# Task 1 基础工程模块报告

## 目的与改动

建立 Java 17 / Spring Boot 3.3.5 后端、Vue 3 / TypeScript / Vite 前端和 Redis 7 + Milvus standalone Compose 基础。后端根包为 `cn.edu.archive`，REST API 前缀为 `/api/v1`。`GET /api/v1/health` 返回 `{"status":"UP"}`。前端首页显示系统名称并获取 API 健康状态。Maven 配置包括 Web、Validation、Actuator、MyBatis-Plus、MySQL、Flyway、Security、JWT、Redis、Spring AI OpenAI、Milvus Java SDK、测试与 JaCoCo。Compose 文件提供 etcd 和 MinIO 等 Milvus 依赖服务。

## 工具链检查

实际检查命令为 `java -version`、`mvn -version`、`node -v`、`npm -v`、`docker --version`、`docker compose version`。

- Java 输出 `java version "17.0.12" 2024-07-16 LTS`。
- Maven 输出 `Apache Maven 3.8.8`，运行时 Java 17.0.12。
- Node 输出 `v14.19.1`。
- npm 输出 `6.14.16`。
- Docker 两条检查均输出 `docker: The term 'docker' is not recognized...`。

由于 Docker Desktop/CLI 不存在且磁盘空间约束明确，本任务未运行安装器或更改 Docker 存储位置。前端锁定 Vite 5，要求 Node.js 18+，因此本机 Node 14 无法运行前端依赖安装、构建或 Vitest。

## 测试与覆盖率

测试源码验证健康端点 HTTP 200 和 JSON 字段，并以 fake Axios 响应验证首页名称与健康状态。严格的先 RED 再 GREEN 顺序没有执行。首次 `mvn test` 的失败先暴露无 DataSource 配置，排除数据库自动配置后又暴露 Spring AI 没有 API Key，加入测试 placeholder 后暴露 Spring Security 对健康 API 返回 401。增加健康端点 permitAll 后测试通过。这些是实现调试记录，不构成先行 RED 测试。

执行 `cd backend; mvn test`，最终输出 `Tests run: 1, Failures: 0, Errors: 0, Skipped: 0` 和 `BUILD SUCCESS`。执行 `mvn verify` 同样输出该测试统计和 `BUILD SUCCESS`。JaCoCo 报告位于 `backend/target/site/jacoco/index.html`，模块行覆盖率 89%，分支覆盖率 n/a，复杂度覆盖率 75%，方法覆盖率 89%。

执行 `cd frontend; npm run build` 得到 `vue-tsc is not recognized as an internal or external command`，npm 提示 `node_modules missing`。执行 `npm run test:coverage` 得到 `vitest is not recognized as an internal or external command`。Vitest 覆盖率未生成，前端覆盖率比例不可报告。

执行 `docker compose -f deploy/compose.yaml config` 得到 PowerShell 错误 `docker: The term 'docker' is not recognized...`，Compose 语法未通过本机 CLI 验证。

## 运行方式

安装 Java 17+、Maven、Node.js 22 LTS 和 Docker Desktop 后，在仓库根目录运行 `docker compose -f deploy/compose.yaml up -d`。进入 `backend` 执行 `mvn spring-boot:run`，进入 `frontend` 执行 `npm install`、`npm run dev`。后端健康 API 地址为 `http://localhost:8080/api/v1/health`。

## 自审与已知限制

自审确认 Compose 未包含真实凭证，MinIO 默认值仅用于本机开发并可用环境变量覆盖。当前安全配置为 HTTP Basic 默认策略，除健康 API 外其余请求需要认证，正式 JWT 流程留待后续任务。本机无法确认 Compose schema、启动 Milvus 或运行前端测试。严格 RED 阶段缺失，报告已如实记录。前端 Vite 5 要求升级 Node 版本并安装依赖后复验。

## Review Fix Round 1

Resolved the Vite development API route with a `/api` proxy to Spring Boot on port 8080 and added a configuration regression test. RED evidence was `expected undefined to match object` before the Vite fix; GREEN is one passing proxy test after the fix. MinIO uses `minioadmin` defaults aligned with Milvus v2.4.15 `MINIO_ACCESS_KEY_ID` / `MINIO_SECRET_ACCESS_KEY`, and MinIO console binds explicitly to `:9001` with localhost port 9001 published.

Validation on Node 24.24.0: `pnpm run test` passed 4 tests, `pnpm run test:coverage` passed at 100% statements/branches/functions/lines (configured threshold 80%), and `pnpm run build` succeeded. `mvn test` and `mvn verify` each passed 1 test. Official Docker Compose v5.8.1 binary passed `docker-compose.exe -f deploy/compose.yaml config`; a placeholder override confirmed MinIO and Milvus credential values stay aligned and the console port remains mapped. Docker containers were not started because Docker Desktop is unavailable. Build emits Vite's >500 kB bundle warning.

Full command output and the official binary SHA256 are in `.superpowers/sdd/2026-12-10-rag-digital-archive/task-1-report.md`.
