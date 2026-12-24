# Task 5 交付汇报：借阅审批与档案授权

## 本次交付

已完成并通过独立审查：员工借阅申请、部门负责人审批、档案管理员授权、归还、撤销、续借及档案级访问校验。

## 功能与页面

- 员工可针对档案的当前有效版本提交借阅申请，填写用途并查看自己的申请/授权期限。
- 部门负责人只看到并处理本部门申请；档案管理员只在负责人通过后设置授权起止时间或驳回。
- 授权生效后 `ArchiveAccessService.canRead` 每次都从 MySQL 校验用户启用状态、档案状态、版本归属/状态、授权人/档案/版本范围、开始时间、截止时间和撤销状态；不缓存授权。
- 员工归还和管理员撤销会即时标记授权撤销。授权到期由查询时计算，不依赖定时任务。
- 续借建立关联的新申请，重新走两级审批。对同一原借阅申请，行锁、子申请检查和 `(renewal_of,status)` 复合索引保证同时只能有一条待处理或有效续借；被驳回、已归还/撤销或授权过期的续借不会永久阻塞后续申请。
- 状态更新由事务、`row_version` 条件更新、审批阶段唯一约束、授权唯一约束和行锁保护。未经授权的角色不能处理相应审批。
- 页面包括员工申请/记录、部门负责人待办和档案管理员授权待办；复用蓝灰工作台样式并提供授权天数输入。

## 测试与覆盖率

- 后端 `mvn clean verify`：70 项测试全部通过，0 失败/错误/跳过。
- 借阅与访问服务包分支覆盖率：73/80 = 91.25%，达到 90% 安全状态机门槛。
- 前端覆盖测试：25 项通过。Task 5 涉及文件覆盖率：行/语句 100%、分支 92.77%、函数 92.3%。`pnpm build` 通过。
- 并发续借 RED 用例在修复前复现两个请求都返回成功；修复后断言一笔成功、一笔 409、仅一条待续借子申请。无效 inbox 阶段返回 400。
- 索引迁移测试在新 UUID schema 中精确验证复合索引列序 `renewal_of,status`，专项迁移测试 1/1、最终完整测试 70/70 通过。
- 每个认证/档案/借阅测试类独立创建和清理自己的 UUID schema，修复了继承测试共享 schema 相互清理的问题。

## 演示和边界

本地前端为 `http://127.0.0.1:5173/`，后端健康端点 `http://127.0.0.1:8080/api/v1/health`。演示库为新建的 `archive_demo_task5_0b99da96566543a3a2bc5a12cd6511dc`，在创建前检查了该名称不存在。浏览器面板曾排队打开本地页面，但本次没有取得可核验的可见渲染截图；报告不声称已完成浏览器视觉验收。

当前未实现正文下载/预览路由。未来加入这些入口时，必须在访问文件前调用本模块 `ArchiveAccessService.canRead`。撤销管理员可用页面和批量审批未纳入本模块。

## GitHub

- 分支：`codex/archive-rag`
- [中文主实现 8aa1878](https://github.com/YiAn-7/rag-digital-archive-management-system/commit/8aa18786068d0a5ee5f7086d828065acf365ec80)
- [并发续借修复 6da995e](https://github.com/YiAn-7/rag-digital-archive-management-system/commit/6da995e0c50e2edf3f3a67a36c8be8a38c1bb4a6)
- [续借复合索引 a693028](https://github.com/YiAn-7/rag-digital-archive-management-system/commit/a69302887a225d457e5baa4d9d553ef02c94ee3b)
- [索引列顺序测试 2c4a9eb](https://github.com/YiAn-7/rag-digital-archive-management-system/commit/2c4a9ebffe55d3cde279aa9a123322680ad85927)
- 当前远端分支 tip 经核验为 `2c4a9ebffe55d3cde279aa9a123322680ad85927`。

完整状态和测试日志见 [技术报告](../module-reports/task-5-loan-access.md)。
