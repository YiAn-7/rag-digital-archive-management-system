# API 概览

所有路径使用 `/api/v1` 前缀。除登录和健康检查外，请求通过 `Authorization: Bearer <accessToken>` 携带 JWT。成功响应包含 `data`，失败响应包含稳定错误码、消息和 `traceId`。

| 能力 | 路径 | 权限 |
| --- | --- | --- |
| 健康与登录 | `GET /health`、`POST /auth/login`、`GET /auth/me` | 健康/登录公开，me 需登录 |
| 档案与版本 | `/archives`、`/archives/{id}`、`/archives/{id}/versions`、`/archives/{id}/submit-review`、`/archives/{id}/approve` | 读取需登录；建档/上传/审核需档案管理员 |
| 借阅和授权 | `POST /loans`、`GET /loans/mine`、`GET /loans/inbox`、`POST /loans/{id}/leader-decision`、`POST /loans/{id}/grant`、`POST /loans/{id}/revoke` | 员工申请；负责人和档案管理员分别处理两阶段 |
| RAG 问答 | `POST /rag/ask` | 需登录；只检索当前有效授权档案 |
| 身份管理 | `GET /admin/users`、`GET /admin/roles`、`GET /admin/departments`、`PATCH /admin/users/{id}/enabled`、`PUT /admin/users/{id}/roles`、`PATCH /admin/users/{id}/department` | 系统管理员 |
| 审计/统计/运营 | `GET /admin/audit`、`GET /admin/statistics`、`/admin/operations/inventory`、`/admin/operations/index-jobs`、`POST /admin/operations/index-jobs/{id}/retry` | 系统管理员或档案管理员按职责访问 |

错误映射包括 `UNAUTHENTICATED`、`ACCESS_DENIED`、`INVALID_REQUEST`、`CONFLICT`、`SERVICE_UNAVAILABLE` 和 `INTERNAL_ERROR`。服务错误消息不回显供应商响应体或密钥。
