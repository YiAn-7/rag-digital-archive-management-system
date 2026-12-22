# 数字档案 RAG 系统

本仓库提供基于 Spring Boot、Vue 3 和 Redis/Milvus 的本机开发骨架。后端需要 Java 17+ 与 Maven，前端需要 Node.js 18+。当前环境记录为 Node.js 14.19.1，不能运行本工程的 Vite 5 工具链，请使用官方 Node.js 22 LTS 安装包后运行前端命令。

## 启动

```powershell
docker compose -f deploy/compose.yaml up -d
cd backend
mvn spring-boot:run
cd ../frontend
npm install
npm run dev
```

健康 API 为 `GET http://localhost:8080/api/v1/health`。Compose 需要 Docker Desktop 与 Docker Compose v2。
