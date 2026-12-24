# Task 3：登录认证与角色权限

## 功能

- `POST /api/v1/auth/login` 使用 BCrypt 校验账号密码，成功后返回 30 分钟 JWT、过期时间和用户档案。
- `GET /api/v1/auth/me` 返回当前用户档案。令牌只包含 `userId`、`sub`、`iat`、`exp`。服务端每次请求都从 MySQL 读取账号启用状态和角色，用户停用或角色变更立即生效。
- 服务端拒绝缺失、空值、类型错误、未来签发（允许 30 秒时钟误差）、篡改和过期的 JWT。未知用户名使用 BCrypt 哑账号哈希执行同成本比较。
- 角色代码为 `EMPLOYEE`、`DEPARTMENT_LEADER`、`ARCHIVE_ADMIN`、`SYSTEM_ADMIN`。Spring 方法级权限在服务端校验，浏览器路由权限只负责界面导航。
- 登录页支持表单校验、加载状态、安全错误提示和小屏布局。JWT 保存在 `sessionStorage`，401 会清除会话。
- `user.name` 直接映射数据库 `username`，本模块使用现有身份表。
- V2 添加四个启用演示账号和一个禁用账号。V1 保持不变。

## 文件

- 后端认证接口、服务、当前用户及 JWT 安全配置位于 `backend/src/main/java/cn/edu/archive/auth/`。
- 演示身份数据位于 `backend/src/main/resources/db/migration/V2__seed_demo_identity.sql`。
- 登录页、工作区、API 会话存储及路由位于 `frontend/src/`。
- 测试包括后端真实 MySQL 认证与角色变更，以及前端表单、会话、401、角色路由和工作区行为。

## 演示登录

| 账号 | 角色 | 密码 |
| --- | --- | --- |
| `demo.employee` | EMPLOYEE | `password` |
| `demo.leader` | DEPARTMENT_LEADER | `password` |
| `demo.archive` | ARCHIVE_ADMIN | `password` |
| `demo.system` | SYSTEM_ADMIN | `password` |

`demo.disabled` 已禁用，不能登录。上线前必须重置全部演示密码，并通过部署环境设置至少 32 字节的 `JWT_SIGNING_KEY`。项目没有签名密钥默认值。

## 验证

后端执行 36 项测试，全部通过，包括登录成功、错误/未知/禁用账号、参数校验、无令牌、Basic 拒绝、到期/篡改/格式错误令牌、错误声明、用户删除或停用、四角色权限拒绝、角色实时撤销、现有 API 四字段包装和原始健康检查。

前端执行 12 项测试，全部通过，包括登录提交/失败、令牌恢复/注销、401 清理、匿名和角色守卫、实际路由懒加载、工作区退出。TypeScript 检查及 Vite 生产构建通过。

| 覆盖范围 | 行覆盖率 | 分支覆盖率 | 函数覆盖率 |
| --- | --- | --- | --- |
| 后端整体 | 97.45%（153/157） | 96.61%（57/59） | — |
| 后端 Auth | 100%（90/90） | 97.37%（37/38） | — |
| 前端整体 | 100% | 98.21% | 100% |
| 前端 API / Store / Router | 100% | 100% | 100% |
| 前端登录页 | 100% | 94.44% | 100% |

后端全局门槛继续为行和分支各 80%，Auth 各包额外检查行 80%、分支 90%。前端全局及 API、Store、Router、登录页分别检查行、分支、函数各 80%，没有增加覆盖率排除。

复验后端时，先设置 D 盘临时目录，在 `try` 中启动独立 MySQL，在 `finally` 中停服。

```powershell
$env:TEMP = 'D:\archive-rag-task3\tmp'
$env:TMP = $env:TEMP
try {
    . ../scripts/test-mysql.ps1 -Action Start
    mvn '-Dmaven.repo.local=D:/maven/repository' clean verify
} finally {
    . ../scripts/test-mysql.ps1 -Action Stop
}
```

前端在 `frontend` 目录运行 `pnpm test:coverage` 与 `pnpm build`。本机使用 Codex 捆绑 Node 24 及 pnpm，包缓存位于 `D:\pnpm-store-archive-rag`。

本次文本证据位于 `D:\archive-rag-task3\backend-red.log`、`frontend-red.log`、`backend-claims-focused.log`、`backend-claims-final.log`、`frontend-coverage.log`、`frontend-build.log`。HTML 覆盖率报告位于 `backend/target/site/jacoco/index.html` 和 `frontend/coverage/index.html`，属于本地构建输出。

## 交付边界

当前界面呈现登录身份和角色工作区，档案管理页面属于后续模块。方法级管理接口测试使用测试控制器，后续业务控制器需声明相应服务端权限。注销清除本地会话，已签发 JWT 最长保留 30 分钟效力，账号停用/删除会立即阻止其请求。改密功能、刷新令牌、验证码和登录限流属于后续扩展。

Vite 提示完整 Element Plus 主包超过 500 kB。生产构建已成功，当前继续保留现有依赖与引入方式。本次完成自动化验证，没有保存浏览器截图或人工浏览器验收证据。

## GitHub 交付记录

- [Task 3 认证实现 `33cf5e8`](https://github.com/YiAn-7/rag-digital-archive-management-system/commit/33cf5e88cff539bd58afa2cbffc35ba30dcdff12)
- [报告链接补充 `a879bda`](https://github.com/YiAn-7/rag-digital-archive-management-system/commit/a879bda2cf8d5af30c35266f1ee60eb7ef766a30)
- [JWT 安全修复 `df8c7ab`](https://github.com/YiAn-7/rag-digital-archive-management-system/commit/df8c7ab7a21004140a257c24bb7c0e59cb9fd177)

最终远端分支在上传时核验到 `df8c7ab`。本模块自动化 UI 与流程测试通过；本次没有完成浏览器人工视觉验收，也未保存页面截图。登录界面采用简洁蓝灰配色，桌面居中表单，加入必填校验、加载状态、通用错误提示和 480px 窄屏样式；登录后的演示工作台采用侧栏、顶栏、角色卡片布局，并有 640px 响应式折叠。
