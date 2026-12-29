# 企业内部档案中心：数字档案借阅与全生命周期管理

基于 Spring Boot、Vue 3、MySQL、Redis、Milvus 和在线 Embedding 的毕业设计原型。系统提供四类角色、双阶段借阅审批、档案版本、权限安全 RAG 问答、审计和盘点管理。

## 本机开发

需要 Java 17、Maven、MySQL 8、Node.js 20+ 与 pnpm。Redis 和 Milvus 可用 Docker Compose 启动：

```powershell
docker compose -f deploy/compose.yaml up -d
```

在 PowerShell 中先配置 MySQL 和 JWT 环境变量（字段见 [.env.example](.env.example)，Spring Boot 不会自动读取 `.env`），然后启动：

```powershell
cd backend
mvn spring-boot:run
```

另开终端运行前端：

```powershell
cd frontend
pnpm install --frozen-lockfile
pnpm dev
```

默认界面为 `http://127.0.0.1:5173/`，RAG 页面为 `/rag`；API 健康检查为 `http://127.0.0.1:8080/api/v1/health`。首次启动时 Flyway 自动建表并插入本机演示身份；演示账号和密码只用于隔离本机库，公开部署前需要更改。

完整启动、百炼 Key 配置与关闭说明见 [本机部署](docs/local-deployment.md)。数据库关系、接口和答辩步骤分别见 [数据库设计](docs/database-design.md)、[API 概览](docs/api-overview.md) 和 [演示脚本](docs/demo-script.md)。

## 验证与报告

模块测试记录与覆盖率见 [模块技术报告](docs/module-reports/)；已推送模块的中文用户汇报见 [交付汇报索引](docs/delivery-reports/README.md)。并发测试默认关闭 RAG 问答，运行前需确认目标是隔离演示环境，步骤见 [JMeter 说明](scripts/load-test/README.md)。

不要提交真实档案、真实个人信息、数据库内容或服务密钥。
