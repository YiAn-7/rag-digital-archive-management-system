# Task 6 文档解析与索引任务

支持 DOCX、TXT 和 PDF。Tika 识别受支持媒体类型并解析 Word/TXT 文本，PDF 使用 PDFBox 逐页提取文本。空文本 PDF、损坏文档、缺失文件和不支持格式均会拒绝处理。上传时现有服务已拒绝无文本 PDF，解析器仍保留自己的空文本检查，防止存储文件变化或任务重试时绕过检查。

DOCX 与 TXT 的非空文本行按文件顺序编号，作为段落位置。PDF 页码和页内段落位置均从 1 开始。片段在页边界结束，避免一个页码无法表示跨页文本。长段落按照 Unicode code point 拆分，片段重叠在同一段落内保留，SHA-256 基于片段 UTF-8 正文计算。片段序号从 0 开始。

任务使用 `rag_index_job` 记录状态、版本、重试次数和安全错误摘要。生成列对 PENDING/RUNNING 版本建立唯一约束，允许同一版本先后重试。`rag_chunk_metadata` 通过 `(job_id, version_id)` 外键绑定对应任务版本，唯一约束保证每个版本的片段位置稳定。worker 使用固定线程数和有界队列，处理失败日志仅记录任务号和异常类型。

版本正文由可信的版本服务以 `archive_version` 与 `archive_file.storage_key` 关系解析为本地 Path。解析器接口只接收该 Path，不接收 API 用户路径。任务成功目前仅表示解析、分块和 MySQL 元数据保存成功。Embedding 和 Milvus 写入属于 Task 7，当前不标记向量化完成。

测试在 D 盘 Java 临时目录生成 DOCX、TXT、文本型 PDF、无文本 PDF 和损坏 DOCX，测试后清理临时样本。MySQL 迁移与任务服务测试各自创建并删除 `archive_test_<UUID>` schema。Focused verification command:

```powershell
mvn -B -f backend/pom.xml '-Dmaven.repo.local=D:/maven/repository' '-Djava.io.tmpdir=D:/archive-rag-mysql-test/tmp' '-Dtest=DocumentParserTest,DocumentChunkerTest,IndexJobSchemaTest' test
```

Focused GREEN 通过 10 项测试。最终 `mvn -B -f backend/pom.xml '-Dmaven.repo.local=D:/maven/repository' '-Djava.io.tmpdir=D:/archive-rag-mysql-test/tmp' clean verify` 通过 80 项测试，无失败、错误或跳过。

最终 JaCoCo 结果如下。解析包 40/40 行、30/36 分支（100%/83.3%）；分块包 65/68 行、36/44 分支（95.6%/81.8%）。两包均超过 80% 门槛，全部覆盖率规则通过。
