# Task 7 在线 Embedding 与 Milvus 索引

## 范围

为 Task 6 的索引 worker 接入 OpenAI 兼容 Embedding HTTP 调用与 Milvus 2.4 向量集合。当前本机示例配置面向阿里云百炼 `text-embedding-v3`，向量维度 1024；地址、模型、Key、批量数、超时、Milvus 地址和 collection 名均可通过进程环境变量配置。Key 不写入仓库。

## 实现

- `OpenAiCompatibleEmbeddingClient` 发送批量文本请求，按响应 `index` 恢复输入顺序；校验数量、维度和向量有限值。连接超时默认 3 秒，读取超时默认 20 秒；HTTP 429、5xx 和连接错误最多重试 2 次，等待 100/200 ms。异常仅包含 HTTP 状态码或固定安全摘要，不记录 Key、请求正文和上游响应体。
- `IndexPipeline` 解析并切片后，每次最多发送 32 条文本；全部批次验证通过后构造稳定 chunk ID 与位置、正文、SHA-256、模型标识，再 upsert 到 Milvus。只有 Milvus 写入完成后才调用 MySQL 事务保存片段元数据并将 job 标记 SUCCEEDED。任何上游失败由 worker 记录安全摘要并标记 FAILED；可沿用 Task 6 的显式重试机制。
- Milvus collection 包含 chunk 主键、archive/version/chunk 位置、正文、hash、模型名与 float vector；向量列按配置维度建立 cosine AUTOINDEX，archive/version 过滤字段建立倒排索引。
- collection description 锁定 embedding model 和维度；复用 collection 时同时校验描述、维度和字段。更换模型时必须配置新 `MILVUS_COLLECTION` 并重建向量。写入拒绝模型标识不匹配的向量，所有搜索自动追加当前 `embedding_model_id` 条件。
- 搜索范围只接受正整数 archive/version id；空 archive 范围恒为空查询，避免意外全库检索。Milvus 客户端延迟到首次索引/搜索操作才连接，所以 Milvus 离线不会阻止档案、借阅等 API 启动。
- `scripts/check-dependencies.ps1` 检查 Docker Compose 配置工具和本机 Redis/Milvus 端口。

## 测试与覆盖率

最终命令：

```powershell
mvn -B -f backend/pom.xml '-Dmaven.repo.local=D:/maven/repository' '-Djava.io.tmpdir=D:/archive-rag-mysql-test/tmp' clean verify
```

全量 115 项测试通过，0 失败、0 错误、0 跳过；JaCoCo bundle 行覆盖 852/882（96.6%）、分支 570/663（86.0%），全局门槛通过。Embedding 包为 57/61 行（93.4%）、48/58 分支（82.8%）；向量包为 150/158 行（94.9%）、157/188 分支（83.5%）；向量两包 80% 覆盖率规则均通过。测试覆盖 HTTP 请求顺序、429/5xx/网络错误重试、错误脱敏、响应结构、分批写入、失败状态、worker 队列上限、模型隔离、collection 维度/字段校验、过滤表达式及 Milvus SDK 请求映射。

MySQL 集成测试仅使用 D 盘独立测试实例和各测试类自建 UUID schema；实例在验证后已停止。Redis 与 Milvus 真实服务没有启动。

## 限制

当前电脑没有 Docker CLI，Redis `6379` 和 Milvus `19530` 均无监听；因此本模块没有执行真实 Milvus smoke test。百炼 API Key 也未配置，HTTP 测试全部使用 MockRestServiceServer，没有消耗线上额度。真实服务联调需要在本机配置百炼 Key 并启动 Milvus/Redis 后运行依赖检查和 smoke test。

本模块只建立在线向量化和索引，不提供问答 API 或页面。后续 Task 8 必须先查询 MySQL 最新 SUCCEEDED 索引任务，再按授权集与当前模型筛选 Milvus 命中，并在进入模型上下文前复核档案授权。
