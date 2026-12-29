# Task 6 交付汇报：文档解析与可追踪分块

## 本次完成

系统现在能从已审核归档版本的可信存储路径读取 DOCX、TXT 和文本型 PDF，提取正文、生成有页码/段落位置的文本片段，并将索引任务和片段元数据写入 MySQL。解析和切片完成后，任务状态不会误报为向量化完成。

## 功能与实现

- Tika 解析 DOCX、TXT，PDFBox 逐页提取文本。损坏文档、空文本、不支持格式和内容/资源超限都会拒绝处理。
- 文本按 Unicode code point 切片，保留配置范围内的重叠；段落空格也计入上限，片段带稳定序号、位置和 SHA-256。
- 输入大小、抽取字符数、PDF 页数、XML 深度、DOCX ZIP 条目数、展开大小和压缩比均有限制，降低超大文件和压缩炸弹造成的资源风险。
- 索引任务在数据库中记录状态和失败摘要，worker 使用固定线程数和有界队列。归档版本关联由数据库复合外键约束。
- 版本文件只能经归档版本服务解析到本地路径，解析器不接收调用方传入的任意路径。

本模块没有新增前端页面。Embedding 服务调用和 Milvus 向量写入属于下一阶段，当前完成状态只代表解析、切片和 MySQL 元数据保存。

## 测试与复核

- `mvn -B -f backend/pom.xml '-Dmaven.repo.local=D:/maven/repository' '-Djava.io.tmpdir=D:/archive-rag-mysql-test/tmp' clean verify`：85 项通过，0 失败、0 错误、0 跳过。
- JaCoCo 解析包：112/119 行（94.1%），52/64 分支（81.3%）。分块包：74/76 行（97.4%），42/50 分支（84.0%）。全项目覆盖率门槛通过。
- 独立复核发现多段落重叠时段间空格没有计入预算。已加入精确回归测试并修正；第二轮复核确认每个 chunk 都不超过配置长度。
- 集成测试使用 D 盘专用 MySQL 临时实例，每个测试自行创建并清理 UUID schema；未操作 Task 5 演示库。

## 本地位置和演示

- 项目目录：`D:\毕业设计项目\archive-rag`
- 详细技术记录：[Task 6 技术报告](../module-reports/task-6-document-processing.md)
- 测试数据库和临时文件均位于 D 盘专用目录。模块不含用户界面，因此本次没有浏览器演示截图；后续前后端联调会打开实际页面供你查看。

## GitHub

- 分支：`codex/archive-rag`
- [文档解析与索引任务实现 ef1f273](https://github.com/YiAn-7/rag-digital-archive-management-system/commit/ef1f273bbbae9cb6aaa29fcf367852739298210a)
- [解析资源上限与首轮切片修正 eeb9454](https://github.com/YiAn-7/rag-digital-archive-management-system/commit/eeb9454e751276dc2b4f4119ad3a1f1a789d3d75)
- [多段落重叠复核修正 07fd18a](https://github.com/YiAn-7/rag-digital-archive-management-system/commit/07fd18adb55bafda8d1519fa511ad29be8520fd2)

推送后会在聊天中核验并报告远端分支版本。
