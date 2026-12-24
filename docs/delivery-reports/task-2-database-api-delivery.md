# Task 2 交付汇报：数据库与接口契约

## 交付结果

已实现、独立审查并上传数据库基础与统一接口契约。该模块为登录、权限和档案业务提供基础，不包含正式登录页面或 JWT 认证。

## 写了哪些功能

- 身份与组织 V1 迁移：用户、部门、角色、权限及两类关联表，共六张表。账号唯一，关联表具备外键及组合主键，用户状态和 BCrypt 字段格式具备约束。
- 统一响应：应用 REST 接口使用 `code/message/data/traceId` 四字段；保留 Task 1 健康检查兼容例外；Actuator 使用其框架原生响应。
- 错误处理：校验失败、非法 JSON、未登录、无权限、找不到资源、请求方法错误和内部异常都有稳定、安全的响应。内部 SQL、异常堆栈和提交的敏感值不回传。
- 请求追踪：校验或生成 traceId，关联响应与日志，并清理线程上下文。
- 配置：数据库、Redis、Milvus、DeepSeek、Embedding 和文件目录通过环境变量配置；在线模型默认不启用，不使用真实密钥运行测试。
- 可复现数据库测试：D 盘独立 MySQL 数据目录、独立 13316 端口、身份核验、启动与停止脚本；不连接现有 MYSQL80 的业务数据目录。

## 测试与审查

最终完整 `clean verify` 通过 24 项测试，无失败、错误或跳过。JaCoCo 对全部生产代码统计：行覆盖率 `78/82 = 95.12%`，分支覆盖率 `20/21 = 95.24%`，通过强制 80% 门槛。

真实 MySQL 8.0.40 验证迁移、重复执行、校验、唯一约束、外键和 CHECK。另有四项测试脚本生命周期检查。最终测试实例已停止、监听已释放、测试 schema 已清理；诊断文件保留在 D 盘。

审查修正了非 `/api` 应用接口未包装的问题，以及测试 MySQL 超时处理不准确的问题。报告已披露未执行的过滤器 403 handler；生命周期 RED 日志为空，该次 RED 无保留输出可核验，未补造证据。

## 当前限制

正式数据库账号登录、四类角色及 JWT 属于 Task 3。当前阶段的临时 Basic 认证不应作为最终系统认证方案。Redis/Milvus 和在线模型的真实连通性尚未验证。BCrypt SQL 约束只验证存储格式，不证明密码经过正确哈希或达到合适成本。

## 文件与上传

- [详细技术报告与运行命令](../module-reports/task-2-database-api-contract.md)
- [数据库测试脚本](../../scripts/test-mysql.ps1)
- 分支：`codex/archive-rag`
- [数据库与接口初版 40d27a9](https://github.com/YiAn-7/rag-digital-archive-management-system/commit/40d27a9823fec99579714d3050eeb0fad58e9247)、[审查修复 43fd12a](https://github.com/YiAn-7/rag-digital-archive-management-system/commit/43fd12a2469fff2ba71b8032f6496745b65ca68a)、[证据说明更正 5672cca](https://github.com/YiAn-7/rag-digital-archive-management-system/commit/5672ccac4e522f90bd20fc876c5d700dee6e0ec9)

上传时已核验远端提交。本模块没有新增用户业务页面，因此无 UI 截图。
