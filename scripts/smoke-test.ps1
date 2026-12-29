param(
    [string]$ApiRoot = 'http://127.0.0.1:8080/api/v1',
    [string]$Username = $(if ($env:ARCHIVE_SMOKE_USERNAME) { $env:ARCHIVE_SMOKE_USERNAME } else { 'demo.archive' }),
    [string]$Password = $(if ($env:ARCHIVE_SMOKE_PASSWORD) { $env:ARCHIVE_SMOKE_PASSWORD } else { 'password' })
)
$ErrorActionPreference = 'Stop'
$checks = [System.Collections.Generic.List[object]]::new()
function Invoke-Check([string]$Name, [scriptblock]$Action) {
    $watch = [Diagnostics.Stopwatch]::StartNew()
    try {
        & $Action
        $watch.Stop()
        $checks.Add([pscustomobject]@{ name=$Name; result='通过'; elapsedMs=$watch.ElapsedMilliseconds })
    } catch {
        $watch.Stop()
        $checks.Add([pscustomobject]@{ name=$Name; result='失败'; elapsedMs=$watch.ElapsedMilliseconds; error=$_.Exception.GetType().Name })
        throw
    }
}

$health = $null
Invoke-Check '服务健康' { $script:health = Invoke-RestMethod -Uri "$ApiRoot/health" -Method Get; if ($script:health.status -ne 'UP') { throw 'health status is not UP' } }
$login = $null
Invoke-Check '演示管理员登录' { $script:login = Invoke-RestMethod -Uri "$ApiRoot/auth/login" -Method Post -ContentType 'application/json' -Body (@{ username=$Username; password=$Password } | ConvertTo-Json -Compress); if ([string]::IsNullOrWhiteSpace($script:login.data.accessToken)) { throw 'login returned no access token' } }
$headers = @{ Authorization = "Bearer $($login.data.accessToken)" }
Invoke-Check '身份信息读取' { $me = Invoke-RestMethod -Uri "$ApiRoot/auth/me" -Headers $headers; if ($null -eq $me.data.id) { throw 'identity response has no id' } }
Invoke-Check '档案目录读取' { $page = Invoke-RestMethod -Uri "$ApiRoot/archives?page=0&size=10" -Headers $headers; if ($null -eq $page.data.records) { throw 'archive response has no records field' } }
Invoke-Check '管理员统计读取' { $stats = Invoke-RestMethod -Uri "$ApiRoot/admin/statistics" -Headers $headers; if ($null -eq $stats.data.archiveStatuses) { throw 'statistics response is incomplete' } }

$checks | ConvertTo-Json -Depth 4
