# Task 1 执行报告

## 状态

Task 1 工程骨架已实现。后端测试通过并生成 JaCoCo 报告。首轮检查时的 Node/Docker 限制及本轮修复验证记录在后文 Review Fix Round 1 中。

## 实现文件

- `README.md` 本地开发要求、服务启动顺序和健康 API 地址。
- `.gitignore` 环境文件、IDE、依赖、构建产物、日志和档案文件排除项。
- `backend/pom.xml` Spring Boot 3.3.5 / Java 17，Web、Validation、Actuator、MyBatis-Plus、MySQL、Flyway、Security、JWT、Redis、Spring AI、Milvus、测试依赖，以及 JaCoCo。
- `backend/src/main/java/cn/edu/archive/ArchiveApplication.java` 应用入口、`GET /api/v1/health` 以及基础安全配置。健康端点开放，其他端点要求认证。当前使用默认 HTTP Basic，JWT 接入留给后续任务。
- `backend/src/test/java/cn/edu/archive/ArchiveApplicationTest.java` MockMvc HTTP 状态和 JSON 字段测试。
- `frontend/package.json` Vue 3、TypeScript、Vite、Element Plus、Vitest 依赖和 scripts。
- `frontend/vite.config.ts`、`frontend/vitest.config.ts`、`frontend/tsconfig.json`、`frontend/index.html` 前端及测试配置。
- `frontend/src/main.ts` 应用挂载。
- `frontend/src/App.vue` 系统名称与 API 状态显示。
- `frontend/src/App.test.ts` fake Axios 响应下的组件测试。
- `deploy/compose.yaml` Redis 7、etcd、MinIO 和 Milvus standalone，含卷、健康检查和 localhost 绑定端口。MinIO 本地默认值可由环境变量覆盖，不含真实凭证。
- `docs/module-reports/task-1-foundation.md` 模块说明。

## 工具链检查

`java -version` 输出 `java version "17.0.12" 2024-07-16 LTS`，`mvn -version` 输出 `Apache Maven 3.8.8`，运行时 Java 17.0.12。`node -v` 输出 `v14.19.1`，`npm -v` 输出 `6.14.16`。Vite 5 要求 Node.js 18+，项目建议 Node.js 22 LTS。

`docker --version` 和 `docker compose version` 均失败，PowerShell 输出 `docker: The term 'docker' is not recognized as a name of a cmdlet, function, script file, or executable program.` 按任务环境约束未运行安装器、未删除或移动用户文件、未修改 Docker 存储设置。

## TDD、测试与覆盖率

没有按要求先运行 RED 再实现。实现过程的失败/修复记录如下，这些不构成先行 RED 证据：

1. 首次 `mvn test` 报 `Failed to determine a suitable driver class`。本骨架阶段排除 DataSource 和 Flyway 自动配置，数据库连接留到后续任务。
2. 随后应用上下文因没有 Spring AI OpenAI API key 而失败。测试上下文增加 `spring.ai.openai.api-key=test-placeholder`，未加入真实密钥。
3. 接着健康端点返回 401，输出 `Status expected:<200> but was:<401>`。基础安全配置现允许健康检查匿名访问。

GREEN 命令 `cd backend; mvn test` 最终输出：

```text
Tests run: 1, Failures: 0, Errors: 0, Skipped: 0
BUILD SUCCESS
```

`cd backend; mvn verify` 也输出相同测试统计和 `BUILD SUCCESS`。JaCoCo 报告位于 `backend/target/site/jacoco/index.html`，模块行覆盖率 89%，分支覆盖率 n/a，复杂度覆盖率 75%，方法覆盖率 89%。任务 brief 未给 Task 1 单独覆盖率门槛，此结果仅覆盖健康 controller。

`cd frontend; npm run build` 退出码为 1，输出：

```text
'vue-tsc' is not recognized as an internal or external command,
operable program or batch file.
npm WARN Local package.json exists, but node_modules missing, did you mean to install?
```

`npm run test:coverage` 退出码为 1，输出：

```text
'vitest' is not recognized as an internal or external command,
operable program or batch file.
npm WARN Local package.json exists, but node_modules missing, did you mean to install?
```

Vitest coverage 未运行，百分比不可报告。未运行 `npm install`，当前 Node 版本低于项目 Vite 5 工具链要求。

`docker compose -f deploy/compose.yaml config` 失败，输出：

```text
docker: The term 'docker' is not recognized as a name of a cmdlet, function, script file, or executable program.
```

Compose YAML 尚未由 Docker Compose CLI 验证。

## 运行方式

具备 Docker Compose v2 后，在仓库根目录运行 `docker compose -f deploy/compose.yaml up -d`。在 `backend` 目录运行 `mvn spring-boot:run`，再在 `frontend` 目录运行 `npm install` 和 `npm run dev`。健康 API 为 `http://localhost:8080/api/v1/health`。前端请使用 Node.js 22 LTS。

## 自审与担忧

未发现真实凭证。Compose 使用本地开发 fallback 值并支持环境变量覆盖。严格 TDD RED 证据缺失，已如实记录。前端测试、coverage、构建以及 Compose schema 验证尚未完成。Spring Security 暂用 HTTP Basic，后续应按设计接入 JWT。依据环境约束未安装 Docker/Node 或改动 Docker 数据盘路径。Github integration 创建公开仓库返回 403，本次不设置 remote、不 push。

## 提交

`chore: scaffold local archive rag application`。短 SHA 在提交后回填。

Commit created: 888cd9e chore: scaffold local archive rag application.

## Review Fix Round 1 (2026-12-23)

### Changes made

- Added `frontend/vite.config.ts` development proxy `/api` → `http://localhost:8080` with `changeOrigin: true`, matching the relative health URL in `App.vue`.
- Added `frontend/viteProxy.test.ts`, a Vite configuration regression test. Added the Node Vitest environment directive because loading esbuild under jsdom produced an unrelated cross-realm `TextEncoder` invariant failure.
- Added a failed-API component test in `frontend/src/App.test.ts` and a `frontend/src/main.test.ts` mount test. Added an 80% floor for frontend statement, branch, function, and line coverage. Set TypeScript `skipLibCheck` to avoid errors in Element Plus/VueUse dependency declarations while retaining strict checking of project source.
- Set MinIO root defaults to the documented `minioadmin` / `minioadmin` local pair. Set Milvus v2.4.15 `MINIO_ACCESS_KEY_ID` and `MINIO_SECRET_ACCESS_KEY` from the same environment variables used by MinIO. Milvus v2.4.15 `configs/milvus.yaml` documents both environment key names and its default pair.
- Added MinIO `--console-address :9001`; retained localhost host mapping `127.0.0.1:9001:9001`.

### RED/GREEN evidence

After adding the proxy regression test but before changing the Vite config, command `pnpm exec vitest run viteProxy.test.ts` failed as expected:

```text
FAIL viteProxy.test.ts > Vite development API routing > proxies the health API to the local Spring Boot server
AssertionError: expected undefined to match object { …(2) }
Expected target: http://localhost:8080
Expected changeOrigin: true
Received: undefined
Test Files  1 failed (1)
Tests  1 failed (1)
```

After adding the proxy configuration, the same command passed:

```text
✓ viteProxy.test.ts (1 test)
Test Files  1 passed (1)
Tests  1 passed (1)
```

The historical first-round note remains accurate: the original implementation was not preceded by RED tests. This fix round does include RED/GREEN evidence for the routing regression.

### Validation commands and outputs

Bundled runtime `node.exe` v24.24.0 was prepended to PATH. pnpm was v11.25.0. pnpm store was directed to `D:\pnpm-store-archive-rag`. `pnpm approve-builds esbuild vue-demi` approved the required local package build scripts, then `pnpm --store-dir D:\pnpm-store-archive-rag install` completed successfully.

`cd frontend; pnpm run test`:

```text
Test Files  3 passed (3)
Tests  4 passed (4)
```

`cd frontend; pnpm run test:coverage`:

```text
Test Files  3 passed (3)
Tests  4 passed (4)
All files | 100 | 100 | 100 | 100
App.vue   | 100 | 100 | 100 | 100
main.ts   | 100 | 100 | 100 | 100
```

The four percentages are statements, branches, functions, and lines. All exceed the configured 80% thresholds.

`cd frontend; pnpm run build`:

```text
> vue-tsc --noEmit && vite build
✓ 1469 modules transformed.
dist/index.html                   0.36 kB │ gzip:   0.30 kB
dist/assets/index-BNuKyElT.css  326.59 kB │ gzip:  44.79 kB
dist/assets/index-BFV8f7Tf.js   935.11 kB │ gzip: 307.86 kB
✓ built in 6.85s
```

Vite emits a warning that the minified JavaScript chunk is larger than 500 kB. Build completed successfully.

`cd backend; mvn test`:

```text
Tests run: 1, Failures: 0, Errors: 0, Skipped: 0
BUILD SUCCESS
```

`cd backend; mvn verify`:

```text
Tests run: 1, Failures: 0, Errors: 0, Skipped: 0
BUILD SUCCESS
```

Official standalone Docker Compose binary was downloaded to `D:\tools\archive-rag\docker-compose.exe` from the Docker Compose GitHub release `v5.8.1`. Its SHA256 matched the official `.sha256` asset: `7a0e8c884521adfb5dbf7c6250f89172cd7f5cb68ce284c401cc3fe1a116f988`. `docker-compose.exe version` output `Docker Compose version v5.8.1`.

`D:\tools\archive-rag\docker-compose.exe -f deploy/compose.yaml config` exited 0 and emitted the resolved service config. It confirmed MinIO command args include `--console-address` and `:9001`, the published port is `9001`, and default Milvus credentials resolve to `minioadmin` for both fields.

A second config validation set placeholder `MINIO_ROOT_USER=review-local-user` and `MINIO_ROOT_PASSWORD=review-local-password`. Filtered output was:

```text
MINIO_ACCESS_KEY_ID: review-local-user
MINIO_SECRET_ACCESS_KEY: review-local-password
- :9001
MINIO_ROOT_PASSWORD: review-local-password
MINIO_ROOT_USER: review-local-user
published: "9001"
```

The environment variables were cleared after this validation. No Docker daemon was available, so service containers were not started.

### Remaining concerns

The UI build still reports a large JavaScript bundle warning from Element Plus. Compose syntax, environment interpolation, console command, port mapping, and credential alignment are validated. Runtime availability of Docker services remains unverified because Docker Desktop/daemon is absent. Strict pre-implementation RED evidence is still missing for the original task implementation, as recorded above.

Fixes committed separately after the original Task 1 commits.

Fix commit subject: `fix: verify archive rag frontend and milvus setup`. The final local short SHA is recorded by Git.

