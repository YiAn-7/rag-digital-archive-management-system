# JMeter 并发测试

`archive-rag-20-users.jmx` 使用 20 个线程、每线程 5 轮；先在隔离演示库执行 `seed-concurrency-users.sql`，创建 20 个独立合成员工账号，JMeter 从 `load-users.csv` 读取账号。默认请求登录和档案目录。借阅申请需要库中已有员工可申请的已发布档案；准备好档案 ID 和版本 ID 后，通过 `-JenableLoan=true -JloanArchiveId=<档案ID> -JloanVersionId=<版本ID>` 开启。RAG 请求默认关闭，避免无意消耗百炼/聊天服务额度；确认在线额度和服务可用后，可用 `-JenableRag=true` 开启低频问答（每线程每轮最多一次）。测试会写入 JMeter `.jtl` 结果文件，不生成真实档案内容。

先启动本机后端，并确认 `GET /api/v1/health` 可用。默认演示账号来自项目的本地迁移种子数据，仅用于本机演示，不能用于真实环境。运行命令：

```powershell
$env:Path = 'D:\Node;' + $env:Path
$env:ARCHIVE_SMOKE_USERNAME = 'demo.archive'
.\scripts\smoke-test.ps1
$jmeter = 'D:\apache-jmeter-5.6.3\apache-jmeter-5.6.3\bin\jmeter.bat'
$env:MYSQL_PWD = '<隔离演示库密码>'
Get-Content -Raw scripts/load-test/seed-concurrency-users.sql | mysql -h 127.0.0.1 -u archive_app archive_rag_task10_demo
Remove-Item Env:MYSQL_PWD
& $jmeter -n -t scripts/load-test/archive-rag-20-users.jmx -l output/jmeter-task10.jtl -e -o output/jmeter-task10-report -Jhost=127.0.0.1 -Jport=8080 -JenableRag=false -JenableLoan=false
```

JMeter 请求会改变登录审计记录、产生借阅申请（仅开启时）并进行真实 RAG 问答（仅开启时），所以仅指向隔离的毕业设计演示库，不要对生产或含真实档案的系统运行。借阅/问答外部模型等待时间与本机接口等待时间需分开解释。提供商限流、缺少授权档案和模型 Key 都会影响结果。

记录线程数、循环数、后端主机/CPU/内存、数据库样本数、模型服务商和型号、启用的请求比例、错误率、吞吐量及 P50/P95/P99 响应时间。未实际运行的项必须留空或标为“未测”，不得从 JMeter 配置推断为实测结果。

