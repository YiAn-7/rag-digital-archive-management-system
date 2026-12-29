# Task 10 交付汇报：并发、故障降级与本机演示

本模块完成本机部署与答辩说明，加入 20 个独立合成账号的 JMeter 并发场景、PowerShell 烟测和依赖故障测试。RAG 检索遇到 Embedding/Milvus 故障时返回脱敏 503；Redis 缓存异常时仍回退 MySQL。借阅和 RAG 压测可在准备档案与在线服务后单独开启。

本机验证：后端 166 项测试全部通过，行覆盖率 97.12%、分支覆盖率 87.48%；前端 48 项测试全部通过，语句/行 100%、分支 93.85%、函数 91.3%，生产构建通过；烟测 5 项通过。JMeter 20 线程 × 5 轮共 120 个请求，错误率 0%，总吞吐 6.31 req/s，整体 P50 11 ms、P95 73 ms、P99 608.91 ms。尾部延迟偏高，且测试未采集 CPU/内存，不能据此宣称稳定容量。

本次未启用借阅和在线 RAG 压测：隔离演示库没有已批准档案/授权，百炼、聊天模型、Redis、Milvus 未配置为可用在线依赖。完整环境、运行步骤和限制见 [Task 10 技术报告](../module-reports/task-10-release-and-load-test.md)。

本机入口为 `http://127.0.0.1:5173/`；部署及演示说明见 [本机部署](../local-deployment.md) 和 [答辩演示脚本](../demo-script.md)。代码与中文说明已推送到 `codex/archive-rag`：[Task 10 测试提交 f19d772](https://github.com/YiAn-7/rag-digital-archive-management-system/commit/f19d77217a05ba393af1b51f5ff13ca60b0cd42e)。
