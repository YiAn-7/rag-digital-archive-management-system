param([string]$WorkRoot = 'D:\archive-rag-task2\fix1-lifecycle')
$ErrorActionPreference = 'Stop'
$scriptPath = Join-Path $PSScriptRoot 'test-mysql.ps1'
$testPath = [IO.Path]::GetFullPath($WorkRoot)
if ([IO.Path]::GetPathRoot($testPath) -ne 'D:\') { throw 'Test artifacts must stay on D:.' }
New-Item -ItemType Directory -Force $testPath | Out-Null
$listener = [Net.Sockets.TcpListener]::new([Net.IPAddress]::Loopback, 0)
$listener.Start()
$testPort = $listener.LocalEndpoint.Port
$passed = 0
function Assert-Failure([scriptblock]$Operation, [string]$Pattern) {
    $caught = $null
    try { & $Operation | Out-Null } catch { $caught = $_.Exception.Message }
    if (!$caught -or $caught -notmatch $Pattern) {
        throw "Expected failure matching '$Pattern', observed '$caught'."
    }
}
try {
    $missingPidRoot = Join-Path $testPath 'missing-pid'
    Assert-Failure { & $scriptPath -Action Stop -WorkRoot $missingPidRoot -Port $testPort } 'occupied|listener|unconfirmed'
    if (!$listener.Server.IsBound) { throw 'Occupied listener was altered.' }
    $passed++

    $wrongPidRoot = Join-Path $testPath 'wrong-pid'
    $mysqlDirectory = Join-Path $wrongPidRoot 'mysql'
    New-Item -ItemType Directory -Force $mysqlDirectory | Out-Null
    Set-Content -LiteralPath (Join-Path $mysqlDirectory 'isolated-test-instance.marker') -Value 'archive-rag isolated test MySQL'
    Set-Content -LiteralPath (Join-Path $mysqlDirectory 'server.pid') -Value $PID
    Assert-Failure { & $scriptPath -Action Stop -WorkRoot $wrongPidRoot -Port $testPort } 'PID does not identify'
    if (!$listener.Server.IsBound -or !(Get-Process -Id $PID)) { throw 'Unrelated test process or listener was altered.' }
    $passed++

    $occupiedRoot = Join-Path $testPath 'occupied-port'
    Assert-Failure { & $scriptPath -Action Start -WorkRoot $occupiedRoot -Port $testPort } 'occupied'
    if (Test-Path -LiteralPath (Join-Path $occupiedRoot 'mysql\data')) { throw 'Occupied-port failure created a datadir.' }
    if (!$listener.Server.IsBound) { throw 'Occupied listener was altered.' }
    $passed++
} finally {
    $listener.Stop()
}
if (Get-NetTCPConnection -LocalPort 13316 -State Listen -ErrorAction SilentlyContinue) {
    throw 'Startup-timeout test requires free port 13316.'
}
$startupError = $null
try {
    & $scriptPath -Action Start -StartupTimeoutSeconds 0 | Out-Null
} catch {
    $startupError = $_.Exception.Message
} finally {
    Start-Sleep -Seconds 2
    & $scriptPath -Action Stop
}
if (!$startupError -or $startupError -notmatch 'readiness timed out' -or
    $startupError -notmatch 'verified|Cleanup unconfirmed') {
    throw "Startup timeout did not report its cleanup state. Observed '$startupError'."
}
if (Get-NetTCPConnection -LocalPort 13316 -State Listen -ErrorAction SilentlyContinue) {
    throw 'Startup-timeout fixture left a listener.'
}
$remaining = @(Get-CimInstance Win32_Process -Filter "name='mysqld.exe'" |
    Where-Object { $_.CommandLine -match [regex]::Escape('D:\archive-rag-mysql-test\mysql\data') })
if ($remaining.Count -gt 0) { throw 'Startup-timeout fixture left an isolated MySQL process.' }
Write-Output "Observed startup timeout cleanup state $startupError"
$passed++
Write-Output "Lifecycle failure checks passed $passed/4."
