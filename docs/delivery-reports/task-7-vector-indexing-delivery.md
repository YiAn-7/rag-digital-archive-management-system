# Task 7 交付汇报：百炼 Embedding 与 Milvus 向量索引

## 本次完成

Task 6 的后台索引任务现在可以解析和切片后调用阿里云百炼兼容接口生成向量，再写入 Milvus，最后保存 MySQL 片段元数据并标记成功。每次最多批量处理 32 个片段；上游异常会安全地标记失败并保留显式重试路径。

## 功能与配置

- 默认模型为 `text-embedding-v3`，向量维度为 1024；服务地址、模型、批量大小和连接/读取超时都可从进程环境配置。
- Embedding Key 从 `EMBEDDING_API_KEY` 读取，不进入代码、日志或报告。HTTP 429、5xx 和连接错误最多重试 2 次；错误摘要不包含上游响应内容。
- Milvus collection 保存档案/版本/位置、正文、内容 hash、模型 ID 和向量；collection 会校验模型与维度，搜索会筛选当前模型，空档案范围不会退化成全库查询。
- Milvus 不在线时，系统其余 API 仍能启动；首次调用索引或向量搜索时才尝试连接。

本模块没有新增前端页面。RAG 问答界面与后端联调预览会放在 Task 8，我会在真实页面联调时打开窗口供你查看。

## 测试与独立复核

- 后端完整验证通过 115 项，0 失败、0 错误、0 跳过。
- 全项目 JaCoCo：行覆盖 96.6%，分支覆盖 86.0%。Embedding 包：93.4% 行、82.8% 分支；向量包：94.9% 行、83.5% 分支；两包均达到 80% 模块门槛。
- 测试覆盖模型请求顺序、重试与脱敏、批量切片、Embedding 失败不标成功、worker 队列上限、Milvus 集合创建/模型维度校验/搜索过滤/删除和空响应。
- 独立复核发现同维度换模型可能混用旧向量。现在 collection 描述锁定模型与维度，upsert 拒绝模型不匹配记录，搜索固定筛选当前模型；第二轮复核通过。
- MySQL 测试在 D 盘隔离实例和 UUID schema 中运行，完成后已停止测试实例。

## 当前环境限制

本机未安装 Docker，Redis 和 Milvus 端口当前未运行；百炼 Key 也没有配置。因此本次验证使用 mock，不声称已完成真实 Milvus 或百炼 smoke test。实际联调前需配置百炼 Key 并启动 Milvus/Redis。运行 `scripts/check-dependencies.ps1` 可检查本机依赖状态。

## 代码与报告

- 项目目录：`D:\毕业设计项目\archive-rag`
- [Task 7 技术报告](../module-reports/task-7-vector-indexing.md)
- 分支：`codex/archive-rag`
- [Task 7 百炼 Embedding 与 Milvus 索引提交 17ccc0a](https://github.com/YiAn-7/rag-digital-archive-management-system/commit/17ccc0a5a61c675fecd9270f2550a1b7d1a1a74d)
