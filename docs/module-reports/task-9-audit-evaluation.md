# Task 9 技术报告：管理界面、审计与 RAG 评测集

## 已实现

- 新增 V7 数据库迁移，记录系统审计事件、问答引用关联和档案盘点记录。
- 档案、借阅、问答、身份管理、盘点与索引重试写入审计；拒绝访问记录为拒绝事件。系统管理员可管理账号启用状态、部门和角色；系统管理员与档案管理员可按职责查询审计、统计、盘点和索引任务。
- 新增统计、失败索引重试、盘点/异常登记 API 与管理页面。公共档案目录使用 Redis 缓存 45 秒；缓存不可用时回退 MySQL，档案写入后清理目录缓存。
- `scripts/demo-data/archives/` 含 20 份完全虚构的 TXT 演示档案；`rag-questions.json` 含 30 条带预期档案、答案标签和拒答标签的问题。
- 新增 `scripts/import-demo-data.ps1` 和 `scripts/evaluate-rag.ps1`，用于向本机系统导入演示档案，并在配置在线依赖后检查拒答准确率、引用命中率及越权泄漏数。

## 验证结果

- 后端 `mvn clean verify`：162 项通过，0 失败、0 错误、0 跳过。JaCoCo 全项目行覆盖率 97.11%、分支覆盖率 87.48%；覆盖率门槛通过。
- 前端 `pnpm test:coverage`：17 个测试文件、48 项通过；语句/行覆盖率 100%、分支覆盖率 93.85%、函数覆盖率 91.3%。使用 Node.js 22.14.0。
- 前端 `pnpm build`：通过。Vite 提示主入口包超过 500 KB，当前为体积提醒，不影响构建；后续可继续按路由拆分。
- `git diff --check`：通过。

## 尚未完成的在线验证

尚未执行真实百炼 Embedding 与聊天模型、Milvus、Redis 的联调，也未实际跑 30 条 RAG 评测。此环境未配置百炼 Key，未确认可用的 Redis/Milvus 服务。现有自动化测试使用模拟依赖验证业务逻辑、权限边界、缓存故障回退和重试行为；报告中的覆盖率不代表在线服务质量或并发容量。

独立复核未发现阻止交付的权限或业务正确性问题。Redis 失效目前通过 `KEYS` 匹配清理公共目录缓存；键量显著增长时可能增加 Redis 阻塞，应在 Task 10 并发优化中评估 `SCAN` 或版本号键方案。评测脚本把接口失败标为不可评测并单独统计，不将其误算为无越权泄漏。

本次没有生成 UI 截图；可通过下方本机入口直接查看管理页面。

本机前端入口：`http://127.0.0.1:5173/`；管理页面需使用对应管理员演示账号登录。演示账号见项目本机配置，不把凭据写入本报告。

## 关键文件

- 后端：`backend/src/main/java/cn/edu/archive/audit/`、`backend/src/main/java/cn/edu/archive/config/RedisCacheConfig.java`、`backend/src/main/resources/db/migration/V7__audit_inventory.sql`
- 前端：`frontend/src/views/admin/`、`frontend/src/api/admin.ts`
- 数据与工具：`scripts/demo-data/`、`scripts/import-demo-data.ps1`、`scripts/evaluate-rag.ps1`

