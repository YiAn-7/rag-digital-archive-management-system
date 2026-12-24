# Task 1 交付汇报：工程基础

## 交付结果

已实现、独立审查并上传前后端工程骨架。它是后续业务的运行基础，尚不是完整档案系统。

## 写了哪些功能

- 后端：Java 17 / Spring Boot 工程；匿名健康检查 `GET /api/v1/health` 返回 `{"status":"UP"}`；其他请求要求认证。
- 前端：Vue 3 / TypeScript 页面展示系统名称和 API 健康状态；Vite 将 `/api` 请求代理到后端 8080 端口。
- 部署配置：Redis、Milvus standalone 及其 etcd、MinIO 依赖；持久化卷、健康检查和本机端口绑定。MinIO 与 Milvus 的凭据配置一致，控制台显式绑定 9001。
- 工程规范：依赖、构建与测试配置、忽略环境文件和上传文件的规则。

## 测试与审查

前端 4 项测试通过，生产构建通过；报告记录的行、分支、语句、函数覆盖率为 100%。但函数指标的被测分母为 0，不能把它当作函数逻辑已经充分覆盖。后端 1 项测试通过，行覆盖率约 89%；骨架没有可统计的业务分支。

Compose 配置解析及环境变量覆盖检查通过。Docker 服务没有启动验证：本机缺少 Docker Desktop/daemon。初次实现缺少严格的先失败后实现记录，已如实保留；代理修复具备 RED/GREEN 证据。

独立审查发现并修复了 API 代理缺失、MinIO/Milvus 凭据不一致、控制台端口设置和验证证据缺失。前端仍有大于 500 kB 的打包提示，待后续页面建设时优化。

## 文件与上传

- [完整模块技术报告](../module-reports/task-1-foundation.md)
- [仓库 README](../../README.md)
- 分支：`codex/archive-rag`
- [交付提交 3a84e1e](https://github.com/YiAn-7/rag-digital-archive-management-system/commit/3a84e1e191708b29c6f581fc0004081538bcf061)

上传时已核验远端提交。后续模块会继续修改工程，因此查看本模块交付状态请使用上面的固定提交链接。界面截图尚未作为本模块交付物生成。
