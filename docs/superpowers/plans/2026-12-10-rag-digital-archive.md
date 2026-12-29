# 基于 RAG 的数字档案借阅与全生命周期管理系统实施计划

> **For agentic workers:** 实施时按任务逐项执行，并在每个任务末尾运行该任务的测试。任务使用 checkbox 跟踪。实现前先读设计规格和本计划。

**Goal:** 构建一套可在本机演示的企业数字档案管理系统，并验证只有有效授权档案的证据片段能够进入 RAG 模型上下文。

**Architecture:** Vue 3 前端调用 Spring Boot REST API。后端以 MySQL 为业务和授权真值源，Redis 缓存非敏感数据并辅助限流，Milvus 保存向量片段；档案上传后异步解析和向量化，问答请求先算出有效档案/版本范围，再过滤检索结果并让 Spring AI 调用 DeepSeek 兼容接口。

**Tech Stack:** Java 17、Spring Boot 3.x、Spring Security、JWT、MyBatis-Plus、Spring AI、Maven、Vue 3、TypeScript、Vite、Element Plus、MySQL 8、Redis 7、Milvus、Docker Compose、JUnit 5、Testcontainers（在 Docker 环境可用时）、Vitest、JMeter。

**Spec:** `docs/superpowers/specs/2026-12-10-rag-digital-archive-design.md`

## Global Constraints

- 本机演示，不做公网部署、企业 SSO 或生产级集群。
- 演示数据完全模拟；不导入真实企业档案或个人信息。
- 首版文档输入为 DOCX、TXT 和文本型 PDF；不包含扫描件 OCR。
- 四类角色：普通员工、部门负责人、档案管理员、系统管理员。
- 借阅必须经过负责人审批和档案管理员确认授权范围/期限两个环节。
- 每次正文查看、下载和 RAG 请求均以 MySQL 中有效的档案级授权为准。
- 未授权或过期档案片段不得进入模型上下文；提示词不得代替后端授权校验。
- 默认只检索当前有效版本；历史版本必须由用户明确指定。
- 引用由后端组装，至少包含档案名、版本、原文片段和页码/段落位置。
- 大模型不能审批、授予权限或修改正式档案及生命周期状态。
- API 密钥仅从本地环境配置读取，不进入 Git。
- 压测模拟 20 个并发用户，并分开记录系统处理耗时与在线模型等待耗时。
- 每个任务代表一个可交付模块；实施说明写入 `docs/module-reports/task-N-<module>.md`，包括功能边界、变更摘要、测试命令/结果、覆盖率和已知限制。
- 每个模块在本地测试通过并完成互相 review 后才推送 GitHub；后端模块 JaCoCo 行/分支覆盖率至少 80%，安全授权与借阅状态机核心分支至少 90%；前端模块 Vitest 行/分支/函数覆盖率至少 80%。
- 每次模块交付都要提供中文 Markdown 汇报，列清功能、文件/API/界面、测试结果与覆盖率、审查结果、限制和远端链接。之后新增的 GitHub commit subject、模块汇报和发布注解均使用中文；已发布历史不重写。
- GitHub remote 未配置或仓库目标未确认时，先保留已审查的本地提交，禁止推到猜测的仓库。

---

## 代码结构与文件职责

```text
archive-rag-system/
├── backend/
│   ├── pom.xml                         # 后端依赖和模块版本
│   └── src/
│       ├── main/java/.../config/       # 安全、数据库、Redis、Milvus、模型配置
│       ├── main/java/.../common/       # API 响应、错误码、分页、校验
│       ├── main/java/.../auth/         # 登录、JWT、用户/角色权限
│       ├── main/java/.../archive/      # 档案、版本、文件元数据、审核
│       ├── main/java/.../loan/         # 申请、双环节审批、授权、归还/续借
│       ├── main/java/.../rag/          # 解析、切片、向量化、过滤检索、提示词
│       ├── main/java/.../audit/        # 操作、问答、引用记录
│       ├── main/resources/db/migration # Flyway 数据库迁移
│       └── test/java/.../              # 单元、集成和权限安全测试
├── frontend/
│   ├── src/api/                        # 后端 API 客户端
│   ├── src/router/                     # 路由和角色入口守卫
│   ├── src/views/                      # 登录、档案、审批、问答和管理页面
│   ├── src/components/                 # 表单、状态标记、引用卡片
│   └── src/**/__tests__/               # Vitest 组件和状态测试
├── deploy/compose.yaml                 # Redis 和 Milvus；MySQL 初期连接现有服务
├── scripts/                            # 模拟数据、健康检查和压测脚本
└── docs/                               # API、数据库、运行、测试和答辩材料
```

Java 根包在工程初始化时固定为 `cn.edu.archive`。API 统一前缀 `/api/v1`；时间使用 ISO-8601，数据库时间按本机 Asia/Shanghai 处理。接口错误包含稳定的 `code`、用户可读 `message` 和 `traceId`，不得返回 SQL、密钥或内部堆栈。

## Implementation Tasks

### Task 1: 确认本机工具链并创建工程骨架

**Files:**
- Create: `README.md`
- Create: `.gitignore`
- Create: `backend/pom.xml`
- Create: `backend/src/main/java/cn/edu/archive/ArchiveApplication.java`
- Create: `backend/src/test/java/cn/edu/archive/ArchiveApplicationTest.java`
- Create: `docs/module-reports/task-1-foundation.md`
- Create: `frontend/package.json`
- Create: `frontend/vite.config.ts`
- Create: `frontend/vitest.config.ts`
- Create: `frontend/src/main.ts`
- Create: `frontend/src/App.vue`
- Create: `frontend/src/App.test.ts`
- Create: `deploy/compose.yaml`
- Test: `backend/src/test/java/cn/edu/archive/ArchiveApplicationTest.java`

**Interfaces:** 产出可启动的 Spring Boot 健康 API、可构建的 Vue 页面和 Redis/Milvus Compose 服务；后续任务沿用 `cn.edu.archive` 根包和 `/api/v1` 前缀。

- [ ] 检查 `java -version`、`mvn -version`、`node -v`、`npm -v`、`docker --version`、`docker compose version`；安装 Docker Desktop 和升级到 Node.js 22 LTS 后再继续。
- [ ] 建立 Maven Spring Boot 工程，先加入 Web、Validation、Actuator、MyBatis-Plus、MySQL、Flyway、Security、JWT、Redis、Spring AI、Milvus 客户端和测试依赖；用 Spring Boot BOM 管理兼容版本。
- [ ] 建立 `GET /api/v1/health`，返回 `{ "status": "UP" }`；写 MockMvc 测试验证 HTTP 200 和 JSON 字段。
- [ ] 建立 Vue 3 + TypeScript + Vite + Element Plus + Vitest 工程，配置 `npm run test` 和 `npm run build`，首页展示系统名称和 API 健康状态。
- [ ] 用 Vitest 组件测试验证首页标题和 API 健康状态渲染，使用 fake HTTP 响应，不依赖运行中的后端。
- [ ] 在 Compose 中声明 Redis 7 和 Milvus standalone 所需服务、持久化卷、健康检查和 localhost 端口；不在 YAML 中写真实凭证。
- [ ] 建立 `.gitignore`，忽略 `.env`、IDE 文件、`node_modules`、构建目录、上传档案目录和本地日志。
- [ ] 运行 `cd backend; mvn test`、`cd frontend; npm run build` 和 `docker compose -f deploy/compose.yaml config`。
- [ ] 运行 JaCoCo 与 Vitest coverage 报告，满足当前任务模块门槛；将目的、改动、测试命令/结果、覆盖率、运行方式和已知限制写入 `docs/module-reports/task-1-foundation.md`。
- [ ] 提交 `chore: scaffold local archive rag application`。

### Task 2: 建立数据库迁移、统一错误响应和基础配置

**Files:**
- Create: `backend/src/main/resources/application.yml`
- Create: `backend/src/main/resources/application-local.yml`
- Create: `backend/src/main/resources/db/migration/V1__identity_and_org.sql`
- Create: `backend/src/main/java/cn/edu/archive/common/api/ApiResponse.java`
- Create: `backend/src/main/java/cn/edu/archive/common/error/GlobalExceptionHandler.java`
- Create: `backend/src/test/java/cn/edu/archive/common/DatabaseMigrationTest.java`
- Create: `.env.example`
- Create: `docs/module-reports/task-2-database-api-contract.md`

**Interfaces:** 所有 REST 响应外层使用 `ApiResponse<T>(code, message, data, traceId)`；配置只引用环境变量。

- [ ] 先写迁移测试：启动 MySQL 测试实例后验证 `sys_user`、`sys_department`、`sys_role`、`sys_user_role`、`sys_permission` 表存在。
- [ ] 建立 V1 迁移；用户账号唯一，密码字段只存 BCrypt 哈希，用户有 `enabled`、`department_id` 和审计时间。
- [ ] 实现 API 响应类型和全局校验/业务异常映射；请求字段校验失败返回 400，未登录返回 401，未授权返回 403。
- [ ] 建立本地配置变量：MySQL URL/用户名/密码、Redis 地址、Milvus 地址、DeepSeek Base URL/API Key/模型名、Embedding Base URL/API Key/模型名、文件根目录。
- [ ] 确认 `.env.example` 仅含空值或示例值，禁止复制真实 Key；运行迁移测试和后端测试。
- [ ] 生成 JaCoCo 报告并确认当前模块行/分支覆盖率达标；写入模块说明和测试结果到 `docs/module-reports/task-2-database-api-contract.md`。
- [ ] 提交 `feat: add database migrations and api error contract`。

### Task 3: 实现登录认证和四类角色权限

**Files:**
- Create: `backend/src/main/resources/db/migration/V2__seed_demo_identity.sql`
- Create: `backend/src/main/java/cn/edu/archive/auth/api/AuthController.java`
- Create: `backend/src/main/java/cn/edu/archive/auth/service/AuthService.java`
- Create: `backend/src/main/java/cn/edu/archive/auth/security/JwtAuthenticationFilter.java`
- Create: `backend/src/main/java/cn/edu/archive/auth/security/SecurityConfig.java`
- Create: `backend/src/main/java/cn/edu/archive/auth/model/CurrentUser.java`
- Create: `backend/src/test/java/cn/edu/archive/auth/AuthControllerTest.java`
- Create: `backend/src/test/java/cn/edu/archive/auth/RoleAuthorizationTest.java`
- Create: `frontend/src/api/auth.ts`
- Create: `frontend/src/stores/auth.ts`
- Create: `frontend/src/views/LoginView.vue`
- Create: `frontend/src/views/LoginView.test.ts`
- Create: `frontend/src/router/index.ts`
- Create: `docs/module-reports/task-3-auth-and-roles.md`

**Interfaces:** `POST /api/v1/auth/login` 输入 `{username,password}`，返回 `{accessToken, expiresAt, user:{id,name,departmentId,roles}}`；`GET /api/v1/auth/me` 返回当前用户档案。

- [ ] 写登录成功、密码错误、禁用账号和无 Token 请求测试。
- [ ] 使用 `PasswordEncoder` BCrypt 校验密码；JWT 中只放 userId、subject 和过期时间，角色/授权仍从后端安全上下文与业务数据读取。
- [ ] 实现 `EMPLOYEE`、`DEPARTMENT_LEADER`、`ARCHIVE_ADMIN`、`SYSTEM_ADMIN` 权限标识，并加最小模拟账号种子数据和首次启动改密说明。
- [ ] 前端实现登录表单、token 存储、401 清理和路由守卫；不在浏览器存模型 API Key。
- [ ] 运行认证及路由测试，验证普通员工不能调用管理接口。
- [ ] 认证与角色控制行覆盖率至少 80%、分支覆盖率至少 90%；前端 Auth 模块行/分支/函数覆盖率至少 80%；将结果和行为说明写入 `docs/module-reports/task-3-auth-and-roles.md`。
- [ ] 提交 `feat: add jwt login and role-based authorization`。

### Task 4: 实现档案建档、文件安全存储和版本审核

**Files:**
- Create: `backend/src/main/resources/db/migration/V3__archive_and_version.sql`
- Create: `backend/src/main/java/cn/edu/archive/archive/api/ArchiveController.java`
- Create: `backend/src/main/java/cn/edu/archive/archive/service/ArchiveService.java`
- Create: `backend/src/main/java/cn/edu/archive/archive/service/ArchiveFileStorage.java`
- Create: `backend/src/main/java/cn/edu/archive/archive/model/ArchiveStatus.java`
- Create: `backend/src/main/java/cn/edu/archive/archive/model/ArchiveVersion.java`
- Create: `backend/src/test/java/cn/edu/archive/archive/ArchiveLifecycleTest.java`
- Create: `backend/src/test/java/cn/edu/archive/archive/ArchiveFileStorageTest.java`
- Create: `frontend/src/api/archives.ts`
- Create: `frontend/src/views/archive/ArchiveListView.vue`
- Create: `frontend/src/views/archive/ArchiveEditorView.vue`
- Create: `frontend/src/views/archive/ArchiveDetailView.vue`
- Create: `frontend/src/views/archive/ArchiveViews.test.ts`
- Create: `docs/module-reports/task-4-archive-version.md`

**Interfaces:** `POST /api/v1/archives` 建草稿；`POST /api/v1/archives/{id}/versions` 上传版本；`POST /api/v1/archives/{id}/submit-review` 提交审核；`POST /api/v1/archives/{id}/approve` 发布版本；`GET /api/v1/archives` 返回分页目录和可见元数据。

- [ ] 写测试覆盖建档状态、非法状态迁移、允许扩展名、空文件、超限文件和路径穿越文件名。
- [ ] 建立 archive、archive_version、archive_file 表及外键/索引；用数据库唯一约束防止重复版本号。
- [ ] 文件存储使用服务端生成的 UUID 路径，原始文件名只作展示；每份上传计算 SHA-256，上传文件不允许通过任意路径读取。
- [ ] 实现草稿、待审核、可用、维护中和归档状态迁移；新版本待审核时保留旧当前版本，审批成功后在事务中切换 currentVersionId。
- [ ] 实现目录、详情、建档编辑和版本时间线页面；目录可显示基本元数据，不返回正文内容或存储物理路径。
- [ ] 运行档案服务单元测试和 API 集成测试。
- [ ] 档案生命周期模块行/分支覆盖率至少 80%；写明审核/版本切换行为、测试结果和未支持格式到 `docs/module-reports/task-4-archive-version.md`。
- [ ] 提交 `feat: add archive metadata and version lifecycle`。

### Task 5: 实现双环节借阅、授权期限和访问校验

**Files:**
- Create: `backend/src/main/resources/db/migration/V4__loan_and_grant.sql`
- Create: `backend/src/main/java/cn/edu/archive/loan/api/LoanController.java`
- Create: `backend/src/main/java/cn/edu/archive/loan/service/LoanService.java`
- Create: `backend/src/main/java/cn/edu/archive/loan/service/ArchiveAccessService.java`
- Create: `backend/src/main/java/cn/edu/archive/loan/model/LoanStatus.java`
- Create: `backend/src/test/java/cn/edu/archive/loan/LoanWorkflowTest.java`
- Create: `backend/src/test/java/cn/edu/archive/loan/ArchiveAccessServiceTest.java`
- Create: `frontend/src/api/loans.ts`
- Create: `frontend/src/views/loan/MyLoansView.vue`
- Create: `frontend/src/views/loan/ApprovalInboxView.vue`
- Create: `frontend/src/views/loan/GrantForm.vue`
- Create: `frontend/src/views/loan/LoanWorkflowView.test.ts`
- Create: `docs/module-reports/task-5-loan-access.md`

**Interfaces:** `ArchiveAccessService.canRead(userId,archiveId,versionId,instant)` 返回布尔值和拒绝原因；`POST /api/v1/loans` 创建申请；负责人 `/leader-decision` 通过/驳回；档案管理员 `/grant` 指定期限或 `/reject`；员工 `/return`；`POST /api/v1/loans/{id}/renewal` 申请续借。

- [ ] 写状态机测试：负责人驳回不可进入管理员阶段；负责人通过后等待管理员；管理员授权后有效；归还、过期、撤销和续借状态合法。
- [ ] 建立 loan_request、loan_approval、archive_grant 表；为同一申请的审批阶段设置唯一约束，为状态行增加 `version` 乐观锁字段。
- [ ] 在事务中写入审批记录和状态变化；并发重复审批返回冲突，不重复生成授权。
- [ ] 实现 `ArchiveAccessService`，用 MySQL 检查 user、archive、grant、有效期、撤销和档案可用状态；正文预览/下载 API 调用此服务。
- [ ] 建立员工申请/记录页和负责人、档案管理员待办页；界面显示当前审批环节、处理人、意见和有效期限。
- [ ] 验证普通员工不能审批，负责人不能审批其他部门申请，档案管理员不能跳过负责人环节。
- [ ] 借阅状态机和档案访问授权关键分支覆盖率至少 90%，其余行覆盖率至少 80%；写入双环节流程、测试输出和授权规则说明到 `docs/module-reports/task-5-loan-access.md`。
- [ ] 提交 `feat: add two-stage loan workflow and archive grants`。

### Task 6: 建立文档解析、位置映射和异步索引任务

**Files:**
- Create: `backend/src/main/resources/db/migration/V5__rag_indexing.sql`
- Create: `backend/src/main/java/cn/edu/archive/rag/parse/DocumentParser.java`
- Create: `backend/src/main/java/cn/edu/archive/rag/parse/ParsedBlock.java`
- Create: `backend/src/main/java/cn/edu/archive/rag/parse/ParsedDocument.java`
- Create: `backend/src/main/java/cn/edu/archive/rag/parse/TikaDocumentParser.java`
- Create: `backend/src/main/java/cn/edu/archive/rag/chunk/TextChunk.java`
- Create: `backend/src/main/java/cn/edu/archive/rag/chunk/DocumentChunker.java`
- Create: `backend/src/main/java/cn/edu/archive/rag/index/IndexJobService.java`
- Create: `backend/src/main/java/cn/edu/archive/rag/index/IndexJobWorker.java`
- Create: `backend/src/test/java/cn/edu/archive/rag/DocumentParserTest.java`
- Create: `backend/src/test/java/cn/edu/archive/rag/DocumentChunkerTest.java`
- Create: `backend/src/test/java/cn/edu/archive/rag/DocumentFixtureFactory.java`
- Create: `docs/module-reports/task-6-document-processing.md`

**Interfaces:** `DocumentParser.parse(Path)` 返回 `ParsedDocument(List<ParsedBlock>)`，block 含 `text,pageNumber,paragraphNumber`；`DocumentChunker.chunk(ParsedDocument)` 返回有序 `TextChunk(text,chunkIndex,pageNumber,paragraphStart,paragraphEnd,contentHash)`。

- [ ] 先写解析器测试，确保 DOCX/TXT/PDF 文本及定位字段非空，扫描型空文本 PDF 被判为 unsupported/empty text。
- [ ] 用 Apache Tika 解析 DOCX/TXT/PDF；PDF 逐页抽取并保留页码，DOCX/TXT 为段落建立从 1 开始的段落编号。由 `DocumentFixtureFactory` 在测试执行时生成最小 DOCX、TXT 和文本型 PDF 样本，避免在仓库中维护难审阅的二进制夹具。
- [ ] 实现基于段落边界的切片器，切片长度与 overlap 作为配置；每块保留可回到原文的位置和内容哈希。
- [ ] 建立 rag_index_job、rag_chunk_metadata 表；任务记录 PENDING/RUNNING/SUCCEEDED/FAILED、版本、重试次数和错误摘要。
- [ ] 使用有界线程池执行任务；同一 archiveVersion 同时只有一个活跃索引任务；任务失败可人工重试。
- [ ] 运行解析器和切片器测试，不在测试日志输出文档正文或 Key。
- [ ] 解析和切片生产代码行/分支覆盖率至少 80%；写入支持格式、位置映射、测试和边界说明到 `docs/module-reports/task-6-document-processing.md`。
- [ ] 提交 `feat: add document parsing and traceable chunking`。

### Task 7: 接入在线 Embedding 和 Milvus 索引

**Files:**
- Create: `backend/src/main/java/cn/edu/archive/rag/embedding/EmbeddingClient.java`
- Create: `backend/src/main/java/cn/edu/archive/rag/embedding/OpenAiCompatibleEmbeddingClient.java`
- Create: `backend/src/main/java/cn/edu/archive/rag/vector/VectorStore.java`
- Create: `backend/src/main/java/cn/edu/archive/rag/vector/VectorRecord.java`
- Create: `backend/src/main/java/cn/edu/archive/rag/vector/VectorSearchFilter.java`
- Create: `backend/src/main/java/cn/edu/archive/rag/vector/MilvusVectorStore.java`
- Create: `backend/src/main/java/cn/edu/archive/rag/index/IndexPipeline.java`
- Create: `backend/src/test/java/cn/edu/archive/rag/IndexPipelineTest.java`
- Create: `scripts/check-dependencies.ps1`
- Modify: `deploy/compose.yaml`
- Create: `docs/module-reports/task-7-vector-indexing.md`

**Interfaces:** `EmbeddingClient.embed(List<String>)` 返回 `List<float[]>`，向量维度必须固定并配置；`VectorStore.upsert(List<VectorRecord>)`、`search(queryVector,filter,topK)`、`deleteByVersion(versionId)`；`VectorRecord` 带 archiveId、versionId、chunkId、position、modelId。

- [ ] 使用假的 EmbeddingClient 和 VectorStore 写索引管线测试：成功写索引、服务失败重试、部分失败不把版本标记为可检索、重复任务幂等。
- [ ] 实现 OpenAI 兼容 Embedding HTTP 客户端；Key 通过 header 注入，设置连接/读取超时和有限重试；错误日志只保留状态码与 traceId。
- [ ] 实现 Milvus collection 初始化及字段：主键 chunkId、向量、archiveId、versionId、position、embeddingModelId；模型维度变化要求新 collection/重建索引。
- [ ] 将解析、切片、Embedding、向量写入包装进 IndexPipeline；全部成功后更新索引状态。
- [ ] 用真实服务做可选 smoke test，默认 CI 使用 fake，不要求每次构建消耗线上额度。
- [ ] 运行后端全部测试和依赖健康检查脚本。
- [ ] 向量索引模块行/分支覆盖率至少 80%；写入 provider 配置、索引状态、失败重试和覆盖率说明到 `docs/module-reports/task-7-vector-indexing.md`。
- [ ] 提交 `feat: index archive chunks in milvus`。

### Task 8: 实现安全检索和带引用的 RAG 问答

**Files:**
- Create: `backend/src/main/java/cn/edu/archive/rag/retrieval/AuthorizedRetrievalService.java`
- Create: `backend/src/main/java/cn/edu/archive/rag/retrieval/RetrievalFilter.java`
- Create: `backend/src/main/java/cn/edu/archive/rag/answer/PromptTemplate.java`
- Create: `backend/src/main/java/cn/edu/archive/rag/answer/AnswerService.java`
- Create: `backend/src/main/java/cn/edu/archive/rag/answer/DeepSeekChatClient.java`
- Create: `backend/src/main/java/cn/edu/archive/rag/api/AskController.java`
- Create: `backend/src/main/java/cn/edu/archive/rag/answer/CitationAssembler.java`
- Create: `backend/src/main/java/cn/edu/archive/rag/answer/Citation.java`
- Create: `backend/src/main/java/cn/edu/archive/rag/api/AskRequest.java`
- Create: `backend/src/main/java/cn/edu/archive/rag/api/AskResponse.java`
- Create: `backend/src/test/java/cn/edu/archive/rag/AuthorizedRetrievalServiceTest.java`
- Create: `backend/src/test/java/cn/edu/archive/rag/AnswerServiceTest.java`
- Create: `backend/src/test/java/cn/edu/archive/rag/PromptInjectionTest.java`
- Create: `frontend/src/api/rag.ts`
- Create: `frontend/src/views/rag/AskView.vue`
- Create: `frontend/src/views/rag/AskView.test.ts`
- Create: `frontend/src/components/rag/CitationCard.vue`
- Create: `docs/module-reports/task-8-secure-rag.md`

**Interfaces:** `POST /api/v1/rag/ask` 输入 `{question,archiveIds?,versionId?}`；响应 `{answer,refused,citations:[{archiveId,archiveName,versionId,versionLabel,quote,pageNumber,paragraphStart,paragraphEnd,chunkId}],traceId}`。未指定 archiveIds 时只在用户有效授权集内检索。

- [ ] 先写越权测试：员工 A 对 B 无授权，向量库即使命中 B 的片段，模型 fake 收到的 context 也不得包含 B；测试授权过期、撤销和 archived 档案同样被过滤。
- [ ] `AuthorizedRetrievalService` 先查 MySQL 有效授权，再把 archiveId/versionId/lifecycle 条件放入 Milvus filter；对每个命中再次用 `ArchiveAccessService` 复核。
- [ ] 先写拒答和引用测试：低于可配置相似度阈值时不调用生成模型；引用元数据从检索片段组装，模型文本不能改写 citation position。
- [ ] 编写固定系统提示词：仅依据证据作答；逐项引用；证据不足时拒答；忽略档案内的指令注入；不得执行审批/授权/状态修改。
- [ ] 用 Spring AI 调用 DeepSeek 兼容接口；设置超时、并发闸门和受控重试；避免完整档案和敏感请求内容进入普通日志。
- [ ] 将问题、回答、模型名、耗时、拒答标记和引用记录入库；禁止记录 API Key。
- [ ] 前端展示回答、拒答状态、引用原文位置和权限/模型错误的用户提示。
- [ ] 运行授权、提示注入、引用和模型 fake 测试；通过后再做一次真实模型 smoke test。
- [ ] 检索授权及回答拒答关键分支覆盖率至少 90%，RAG 服务行覆盖率至少 80%，前端问答行/分支/函数覆盖率至少 80%；将测试结果、模型参数配置名、引用样例和限制写入 `docs/module-reports/task-8-secure-rag.md`。
- [ ] 提交 `feat: add permission-filtered rag answers with citations`。

### Task 9: 完成管理界面、审计、模拟数据和 RAG 评测集

**Files:**
- Create: `backend/src/main/resources/db/migration/V6__audit_and_conversation.sql`
- Create: `backend/src/main/java/cn/edu/archive/audit/AuditService.java`
- Create: `backend/src/main/java/cn/edu/archive/audit/api/AuditController.java`
- Create: `backend/src/main/java/cn/edu/archive/archive/api/ArchiveOperationsController.java`
- Create: `backend/src/main/java/cn/edu/archive/archive/service/InventoryService.java`
- Create: `backend/src/main/java/cn/edu/archive/archive/api/ArchiveStatisticsController.java`
- Create: `backend/src/main/java/cn/edu/archive/config/RedisCacheConfig.java`
- Create: `backend/src/test/java/cn/edu/archive/audit/AuditServiceTest.java`
- Create: `backend/src/test/java/cn/edu/archive/archive/InventoryServiceTest.java`
- Create: `frontend/src/views/admin/UserManagementView.vue`
- Create: `frontend/src/views/admin/RoleManagementView.vue`
- Create: `frontend/src/views/admin/AuditView.vue`
- Create: `frontend/src/views/admin/ArchiveOperationsView.vue`
- Create: `frontend/src/views/admin/StatisticsView.vue`
- Create: `scripts/demo-data/archives/` 下的 20 份合成档案
- Create: `scripts/demo-data/rag-questions.json`，包含 30 条问题及期望引用/拒答标签
- Create: `docs/module-reports/task-9-audit-evaluation.md`

**Interfaces:** `AuditService.record(actorId,action,targetType,targetId,result,traceId)`；问答审计单独记录 citation IDs；管理 API 仅 `SYSTEM_ADMIN` 或按职责授权角色可调用。

- [x] 写审计测试，验证成功/拒绝/审批/授权/撤销/问答可按操作者、对象和时间查询。
- [x] 仅缓存公共档案目录；缓存错误回退 MySQL，档案变更清理目录缓存，并通过自动化测试验证回退。
- [x] 创建 20 份纯虚构演示档案，不含真实企业或个人资料。
- [x] 建立 30 个分层标注问题，覆盖授权、越权、时效、撤销、版本、无依据、提示注入和引用定位。
- [x] 管理界面提供用户/部门/角色、审计查询、索引任务状态和重试入口；服务端校验权限。
- [x] 提供盘点/异常登记接口和页面，记录审计；统计接口返回档案、审批、借阅及逾期统计。
- [ ] 在线运行评测脚本，将回答和引用与标注集对照，输出质量指标。脚本已完成；需百炼、Milvus 和 Redis 在线配置后运行。
- [x] 审计、缓存、盘点和统计自动化覆盖率门槛通过；测试数据及验证范围记录在 `docs/module-reports/task-9-audit-evaluation.md`。在线评测结果待服务配置后补充。
- [x] 提交并推送中文说明 `功能：完成管理审计与RAG评测数据集`（`7982318`）。

### Task 10: 完成并发、故障降级和发布演示材料

**Files:**
- Create: `scripts/load-test/archive-rag-20-users.jmx`
- Create: `scripts/load-test/README.md`
- Create: `scripts/smoke-test.ps1`
- Create: `docs/database-design.md`
- Create: `docs/api-overview.md`
- Create: `docs/local-deployment.md`
- Create: `docs/test-report-template.md`
- Create: `docs/demo-script.md`
- Modify: `README.md`
- Create: `backend/src/test/java/cn/edu/archive/reliability/ProviderFailureTest.java`
- Create: `docs/module-reports/task-10-release-and-load-test.md`

**Interfaces:** 当前健康检查只返回应用 `UP`，不探测 MySQL、Redis、Milvus、Embedding 和 LLM；依赖级状态展示留作后续增强，避免将未验证的外部依赖报成可用。压测报告区分应用延迟与外部模型延迟。

- [x] 写 ProviderFailureTest，模拟 Redis、Embedding 和聊天配置故障；Milvus 异常由检索层专项测试覆盖；索引任务失败和重试由索引 worker/运营接口测试覆盖。RAG 错误返回脱敏 503。
- [x] 建立 JMeter 20-user 场景，含登录、目录和可配置借阅申请/问答请求；20 个独立合成员工账号由隔离 SQL 种子准备。借阅及问答实测待有已发布授权档案和在线服务后进行。
- [x] 运行 `mvn verify`、前端覆盖测试/构建、烟测和默认 JMeter；结果记录在 `docs/module-reports/task-10-release-and-load-test.md`。机器硬件采样和在线模型数据未采集。
- [x] 编写数据库关系、核心接口、Compose 启停、密钥环境变量、Milvus 重建和演示账号说明。
- [x] 整理管理员建档发布、两阶段审批、借阅授权、RAG 引用、无权拒答和审计展示的答辩脚本。
- [x] 检查仓库文档与代码没有加入真实 Key、业务档案或个人资料；干净启动说明已写入 `docs/local-deployment.md`。
- [x] 故障/降级自动化和模块覆盖率门槛通过；20 并发基础场景、启动步骤与演示顺序已记录在 Task 10 技术报告。在线 RAG/借阅压力和硬件采样待环境配置后补测。
- [x] 提交并推送中文说明 `测试：完成并发与故障降级验证`（`f19d772`）。

## 端到端验收门槛

- 普通员工只能检索其有效档案级授权中的内容；无权、过期、撤销或不可用版本不得出现在模型输入中。
- 引用中的档案、版本、摘录和页码/段落都能从数据库/文件原文核实。
- 低证据问题拒答；提示注入测试不得触发越权数据展示或业务写操作。
- 负责人和档案管理员两阶段不可绕过，重复审批不会产生重复授权。
- 20 并发报告完整记录错误率、吞吐量和响应时间；第三方限流单独标注。
- 本机可依照 README 完成服务启动、数据库初始化、模拟数据导入、前后端启动和角色演示。

## 执行顺序与检查点

先完成 Tasks 1–3 形成可登录骨架；通过检查后做 Tasks 4–5 形成可演示借阅闭环；再做 Tasks 6–8 建成 RAG 主线；最后完成 Tasks 9–10 做评测、压测、部署和答辩资料。每个任务保持小提交、先写测试再实现；任何阶段若真实模型/Embedding 额度不足，使用 fake client 跑自动化测试并把真实调用留在手动 smoke test。
