# Task 6 交付报告

## 范围

- Apache Tika 3.2.3 和 PDFBox 3.0.3 处理 DOCX、TXT 与文本 PDF。
- 建立一基页码/段落定位、Unicode code point 安全的段落切片、片段 SHA-256。
- Flyway V5 建立索引任务和片段元数据。活跃版本任务唯一，失败任务允许管理员侧调用服务重试。版本关联由复合外键强制。
- 固定大小、有界队列后台 worker 解析可信归档版本路径并保存片段元数据。没有加入 Embedding 或 Milvus 调用。

## RED/GREEN

首轮运行先加入解析器和切片器测试。缺少生产接口时编译失败。补充实现后，测试暴露无文本扫描 PDF、错误的长段落重叠和跨页位置歧义，随后增加媒体类型/空文本校验、Unicode 尾部重叠与页边界重置。MySQL 测试发现 `LAST_INSERT_ID()` 在不同 JDBC 连接上不可依赖，任务创建改用 `GeneratedKeyHolder`。测试夹具 BCrypt 值复用已有测试常量。

Focused GREEN 命令：

```powershell
$env:TEMP='D:/archive-rag-mysql-test/tmp'
$env:TMP='D:/archive-rag-mysql-test/tmp'
$env:MAVEN_OPTS='-Djava.io.tmpdir=D:/archive-rag-mysql-test/tmp'
$env:MYSQL_TEST_URL='jdbc:mysql://127.0.0.1:13316/'
$env:MYSQL_TEST_USER='root'
$env:MYSQL_TEST_PASSWORD=''
mvn -B -f backend/pom.xml '-Dmaven.repo.local=D:/maven/repository' '-Djava.io.tmpdir=D:/archive-rag-mysql-test/tmp' '-Dtest=DocumentParserTest,DocumentChunkerTest,IndexJobSchemaTest' test
```

Focused GREEN 通过 10 项测试，无失败或跳过。最终完整命令 `mvn -B -f backend/pom.xml '-Dmaven.repo.local=D:/maven/repository' '-Djava.io.tmpdir=D:/archive-rag-mysql-test/tmp' clean verify` 通过 80 项测试，无失败、错误或跳过。

JaCoCo 解析包 40/40 行、30/36 分支（100%/83.3%），分块包 65/68 行、36/44 分支（95.6%/81.8%）。完整 coverage gate 通过。MySQL 测试创建并清理自身 `archive_test_<UUID>` schema。文件样本在 D 盘临时目录生成并清理。任务没有调用 Embedding 或 Milvus。

## 提交

`a52cb41 feat: 增加文档解析与可追踪分块`
