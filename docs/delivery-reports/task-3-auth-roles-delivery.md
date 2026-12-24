# Task 3 交付汇报：登录认证与角色权限

## 本次交付

已完成登录、JWT 鉴权和四类角色，并通过自动化测试、覆盖率门槛和两轮独立审查后推送至 GitHub。

## 功能变化

- 登录接口：员工、部门负责人、档案管理员和系统管理员用账号密码登录；密码使用 BCrypt 校验。未知账号、错误密码和禁用账号返回统一提示。
- JWT：服务端签发 30 分钟令牌，只包含 userId、sub、iat、exp。必须通过外部环境变量配置不少于 32 字节的签名密钥，没有代码默认密钥。
- 每请求授权：后端每次根据 userId 从 MySQL 重读账号启用状态和角色，不信任 JWT 中携带的角色。管理员停用账号或移除角色后，后续请求会立即失去相应权限。
- 令牌严格校验：拒绝缺失、空值或格式错误的 iat/exp，拒绝比服务器时间超前超过 30 秒的 iat，并验证签名、过期时间和用户状态。
- 前端登录：支持账号/密码必填验证、提交加载状态、统一失败提示。令牌存入 `sessionStorage`，刷新后调用 `/me` 恢复身份，收到 401 时清理会话。
- 路由与工作台：匿名访问跳转登录；登录后展示身份和角色；角色受限路由由前端引导，同时后端方法权限才是真正的访问控制。退出会清理浏览器会话。
- V2 Flyway 迁移：创建四个虚构可用演示账号和一个禁用账号；没有真实个人资料。

## 页面方向

保持 Vue 3 + Element Plus 既定技术栈。登录页使用清爽的浅灰背景、白色表单卡片和克制蓝色主按钮；工作台使用轻量侧栏、顶栏和信息卡片，窄屏下导航转为纵向布局。页面具备焦点样式、表单标签和错误提示。

本模块完成了自动化组件与路由测试，但本轮没有人工浏览器视觉验收，也没有保存界面截图；不能把功能测试当作截图或视觉验收。

## 测试与覆盖率

- 后端：39 项测试通过，0 失败/错误/跳过。真实 MySQL 8.0.40 运行 V2 迁移和认证集成测试；测试实例在 finally 中停止、测试端口释放。
- 全部后端生产代码：行 `153/157 = 97.45%`，分支 `57/59 = 96.61%`。
- Auth 代码：行 `90/90 = 100%`，分支 `37/38 = 97.37%`；security 包分支 `25/26 = 96.15%`，超过 90% 门槛。
- 前端：12 项测试通过；全局行/函数 100%、分支 98.21%。登录、Store、Router 分文件门槛也通过。
- `vue-tsc --noEmit` 与 Vite 生产构建通过。Element Plus 完整引入仍触发主包大于 500 kB 的警告，留待页面规模稳定后按需加载。

## 演示账号

| 角色 | 账号 |
| --- | --- |
| 普通员工 | `demo.employee` |
| 部门负责人 | `demo.leader` |
| 档案管理员 | `demo.archive` |
| 系统管理员 | `demo.system` |

演示密码均为 `password`；`demo.disabled` 账号不可登录。任何共享部署前都要更换所有演示密码，并设置自己的 JWT 签名密钥。

## 已知边界

注销在客户端清理 sessionStorage；已签发令牌最长仍有效 30 分钟，但禁用/删除账号后会在下一次后端校验立即拒绝。改密、刷新令牌、验证码和登录限流未纳入本模块。用户显示名称目前映射 `username`。完整档案业务页面会由后续模块实现。

## GitHub

- 分支：`codex/archive-rag`
- [实现提交 33cf5e8](https://github.com/YiAn-7/rag-digital-archive-management-system/commit/33cf5e88cff539bd58afa2cbffc35ba30dcdff12)
- [报告链接补充 a879bda](https://github.com/YiAn-7/rag-digital-archive-management-system/commit/a879bda2cf8d5af30c35266f1ee60eb7ef766a30)
- [JWT 审查修复 df8c7ab](https://github.com/YiAn-7/rag-digital-archive-management-system/commit/df8c7ab7a21004140a257c24bb7c0e59cb9fd177)
- [查看当前项目仓库](https://github.com/YiAn-7/rag-digital-archive-management-system/tree/codex/archive-rag)

完整实现、测试命令、RED/GREEN 记录与审查结论见 [模块技术报告](../module-reports/task-3-auth-and-roles.md)。
