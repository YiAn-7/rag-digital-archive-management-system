# 数据库设计

系统用 MySQL 保存身份、档案版本、借阅授权、索引任务、问答历史、审计和盘点数据；向量与授权检索元数据保存在 Milvus；档案原文件保存在配置的本地文件根目录。Flyway V1–V7 负责从空库建表和写入本机演示账号。

主要关系：

- `sys_user` 与 `sys_role` 通过 `sys_user_role` 形成多对多关系，用户和部门关联。
- `archive` 一对多关联 `archive_version`，版本通过 `archive_file` 指向内容文件，并保留审核者和当前版本。
- `loan_request` 记录两阶段借阅审批；`loan_approval` 唯一约束每个申请的阶段记录；`archive_grant` 保存档案或版本级有效期、撤销时间。
- `rag_index_job` 管理异步解析和向量写入；`rag_chunk_metadata` 与 Milvus chunk ID 关联并保存页码、段落和内容摘要。
- `rag_qa_record` 与 `rag_qa_citation` 保存问答及引用定位；`sys_audit_event` 与 `sys_audit_citation` 保存操作事件及其引用关联。
- `archive_inventory_check` 保存盘点和异常登记。

Redis 仅缓存公开档案目录分页结果，45 秒过期；用户授权、个人问答和个人统计不进入 Redis。缓存访问失败时读取 MySQL。

完整约束以 `backend/src/main/resources/db/migration/` 内迁移 SQL 为准。演示时使用专用库 `archive_rag`，不要让迁移连接生产库。
