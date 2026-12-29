# 模块交付汇报

每个模块在测试、覆盖率检查和独立审查通过并成功推送 GitHub 后，提供一份面向用户的 Markdown 汇报，并在聊天中给出本地文件与远端提交链接。未验证、未审查或未上传的工作不能写为已交付。

## 已交付

| 模块 | 汇报 | 交付版本 |
| --- | --- | --- |
| Task 1 工程基础 | [交付汇报](task-1-foundation-delivery.md) | `3a84e1e` |
| Task 2 数据库与接口契约 | [交付汇报](task-2-database-api-delivery.md) | `5672cca` |
| Task 3 登录认证与角色权限 | [交付汇报](task-3-auth-roles-delivery.md) | `df8c7ab` |
| Task 4 档案建档与版本审核 | [交付汇报](task-4-archive-version-delivery.md) | `052a53f` |
| Task 5 借阅审批与档案授权 | [交付汇报](task-5-loan-access-delivery.md) | `2c4a9eb` |
| Task 6 文档解析与可追踪分块 | [交付汇报](task-6-document-processing-delivery.md) | `07fd18a` |
| Task 7 百炼 Embedding 与 Milvus 向量索引 | [交付汇报](task-7-vector-indexing-delivery.md) | `17ccc0a` |
| Task 8 权限安全 RAG 问答 | [交付汇报](task-8-secure-rag-delivery.md) | `02d6148` |
| Task 9 管理界面、审计与 RAG 评测集 | [交付汇报](task-9-audit-evaluation-delivery.md) | `7982318` |
| Task 10 并发、故障降级与本机演示 | [交付汇报](task-10-release-and-load-test-delivery.md) | `f19d772` |

详细测试记录另见 [模块技术报告](../module-reports/)。UI 的统一要求见 [界面方向与调研](../design/ui-direction.md)。

## 后续每份汇报的内容

1. 本次完成什么，用户能够使用哪些功能。
2. 后端接口、数据结构与前端页面的具体变化。
3. 关键文件与本地启动、演示入口。
4. 实际执行的测试、通过数量和覆盖率，明确统计范围。
5. 独立审查发现的问题及修复结果。
6. GitHub 分支、完整提交链接及上传确认。
7. 当前限制与下一模块；涉及 UI 时附实际界面截图或预览说明，未截图则明确说明。

## 存放规则

项目代码、报告、调研和生成文件均保存在 `D:\毕业设计项目\archive-rag` 或明确的 D 盘专用工具、缓存目录。不得把用户任务书、真实档案、密钥或数据库内容加入公开仓库。
