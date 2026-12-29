# 本机部署

## 前置条件

- Windows PowerShell、Java 17、Maven 3.9+、MySQL 8、Git。
- 前端需要 Node.js 20+（建议 22 LTS）和 pnpm 11；当前项目锁文件由 pnpm 管理。
- Redis 7 和 Milvus 2.4 可通过 Docker Compose 启动。Embedding/聊天服务只在启用线上 RAG 时需要。

## 依赖与数据库

从 D 盘项目根目录启动向量依赖：

```powershell
docker compose -f deploy/compose.yaml up -d
```

创建专用数据库 `archive_rag` 和独立应用账号，再为当前 PowerShell 会话设置环境变量。密码和 JWT 签名密钥不要写进仓库：

```powershell
$env:MYSQL_URL = 'jdbc:mysql://127.0.0.1:3306/archive_rag?serverTimezone=Asia/Shanghai'
$env:MYSQL_USERNAME = 'archive_app'
$env:MYSQL_PASSWORD = '<本地数据库密码>'
$env:JWT_SIGNING_KEY = '<至少 32 字节的随机私密值>'
$env:REDIS_HOST = '127.0.0.1'
$env:REDIS_PORT = '6379'
$env:MILVUS_URI = 'http://127.0.0.1:19530'
$env:ARCHIVE_FILE_ROOT = 'D:/archive-rag-files'
```

Flyway 会在首次启动时运行 V1–V7。V2 会创建四类本机演示身份（员工、部门负责人、档案管理员、系统管理员），初始演示密码为 `password`；只用于隔离演示库，公开部署前必须更改或关闭。

## 启动

```powershell
cd D:\毕业设计项目\archive-rag\backend
mvn spring-boot:run
```

另开 PowerShell 启动前端：

```powershell
cd D:\毕业设计项目\archive-rag\frontend
$env:Path = 'D:\Node;' + $env:Path # 本工作区的 Node 22 便携版；若已安装 Node 22 可省略
pnpm install --frozen-lockfile
pnpm dev
```

默认前端地址为 `http://127.0.0.1:5173/`，问答页为 `/rag`；健康接口为 `http://127.0.0.1:8080/api/v1/health`。管理员功能需要相应演示账号。演示数据可用 `scripts/import-demo-data.ps1` 导入；脚本默认只上传待审核版本，`-SubmitAndApprove` 会改变数据库状态。

## 启用百炼 Embedding 和聊天模型

只有在确认外部额度、网络和数据授权后才配置。设置 `EMBEDDING_BASE_URL`、`EMBEDDING_API_KEY`、`EMBEDDING_MODEL=text-embedding-v3`、`EMBEDDING_DIMENSIONS=1024`，并将 `AI_EMBEDDING_PROVIDER=openai`；设置聊天兼容服务的 `DEEPSEEK_BASE_URL`、`DEEPSEEK_API_KEY`、`DEEPSEEK_MODEL`，并设置 `AI_CHAT_PROVIDER=openai`。Key 仅通过环境变量输入，不能进 Git、日志或报告。

## 关闭与恢复

通过 `docker compose -f deploy/compose.yaml down` 停止容器。未加 `-v` 时保留命名卷；删除卷会清除 Redis/Milvus 演示数据。MySQL 由本机服务单独管理。Milvus 向量可通过档案管理页面对失败索引重试；需要完整重建时应在隔离库中重新索引已批准版本。
