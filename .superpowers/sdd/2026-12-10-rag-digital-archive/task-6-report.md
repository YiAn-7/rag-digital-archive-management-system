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

`ef1f273 feat: 增加文档解析与可追踪分块`

## 独立复核修正

- 分块器计算重叠后会考虑下一段落的长度，必要时按可用空间缩短重叠，避免生成超过配置上限的 chunk。回归样例 max 10、overlap 3、输入 8/4/8 code point，所有结果均不超过 10。
- 解析输入限制为 20 MiB。Tika 文本限制默认 2,000,000 字符，PDF 限制默认 1,000 页。Tika `SecureContentHandler` 设置 64 MiB 输出、100:1 压缩比、40 层 XML 深度、10 层包条目深度。DOCX ZIP 预检验证 10,000 条目上限、64 MiB 未压缩总量以及对大于 1 MiB 单条目执行 100:1 压缩比限制。POI `ZipSecureFile` 限制属于 JVM 全局，设置为 100:1、64 MiB、10,000 条目、2,000,000 字符。
- 复核回归测试覆盖 13 项解析器与分块器行为。生成的高压缩比 DOCX 小于 10 KiB、逻辑文本 2 MB，解析按 413 拒绝。
- 最终 `mvn -B -f backend/pom.xml '-Dmaven.repo.local=D:/maven/repository' '-Djava.io.tmpdir=D:/archive-rag-mysql-test/tmp' clean verify` 通过 84 项测试，无失败、错误或跳过。
- 修正后解析包覆盖 112/119 行、52/64 分支（94.1%/81.3%），分块包覆盖 71/73 行、39/48 分支（97.3%/81.3%）。全部覆盖率 gate 通过。
- 独立复核发现多段落重叠未计入段落分隔空格，可令 chunk 超限。修正时先从预算扣除段间分隔符，并补充了精确输出和最大长度回归断言。第二轮独立复核通过。
- 修复后 `clean verify` 通过 85 项测试，无失败、错误或跳过；解析包覆盖 112/119 行、52/64 分支（94.1%/81.3%），分块包覆盖 74/76 行、42/50 分支（97.4%/84.0%）。所有覆盖率门槛通过。
- 资源限制和首轮切片修正提交：`eeb9454 fix: 限制解析资源并修复切片长度`。多段落 overlap 复核修正与最终验证由后续提交记录。
