param(
    [ValidateSet('Start', 'Stop')][string]$Action = 'Start',
    [string]$MySqlHome = 'D:\Mysql Install',
    [string]$WorkRoot = 'D:\archive-rag-mysql-test',
    [int]$Port = 13316
)
$ErrorActionPreference = 'Stop'
$workPath = [System.IO.Path]::GetFullPath($WorkRoot)
if ([System.IO.Path]::GetPathRoot($workPath) -ne 'D:\' -or $workPath.TrimEnd('\') -eq 'D:') {
    throw 'WorkRoot must be a dedicated directory on D:.'
}
$server = Join-Path $MySqlHome 'bin\mysqld.exe'
$client = Join-Path $MySqlHome 'bin\mysqladmin.exe'
$mysqlPath = Join-Path $workPath 'mysql'
$dataPath = Join-Path $mysqlPath 'data'
$tempPath = Join-Path $workPath 'tmp'
$pidPath = Join-Path $mysqlPath 'server.pid'
$marker = Join-Path $mysqlPath 'isolated-test-instance.marker'
$env:TEMP = $tempPath
$env:TMP = $tempPath

if ($Action -eq 'Stop') {
    if (!(Test-Path -LiteralPath $pidPath)) { Write-Output 'Isolated MySQL is already stopped.'; return }
    if (!(Test-Path -LiteralPath $marker)) { throw 'Isolated test instance marker is missing.' }
    $serverPid = [int](Get-Content -LiteralPath $pidPath -Raw).Trim()
    $running = Get-CimInstance Win32_Process -Filter "ProcessId = $serverPid"
    $datadirPattern = '(?:^|\s)"?--datadir="?' + [regex]::Escape($dataPath) + '"?(?:\s|$)'
    $portPattern = "(?:^|\s)--port=$Port(?:\s|$)"
    if (!$running -or $running.ExecutablePath -ne $server -or
        $running.CommandLine -notmatch $datadirPattern -or $running.CommandLine -notmatch $portPattern) {
        throw 'PID does not identify the dedicated isolated test server.'
    }
    & $client --protocol=TCP --host=127.0.0.1 "--port=$Port" --user=root shutdown
    if ($LASTEXITCODE -ne 0) { throw 'Graceful MySQL shutdown failed.' }
    Wait-Process -Id $serverPid -Timeout 30 -ErrorAction SilentlyContinue
    Write-Output 'Stopped isolated MySQL. Datadir and diagnostic logs retained on D:.'
    return
}

if (Get-NetTCPConnection -LocalPort $Port -State Listen -ErrorAction SilentlyContinue) {
    throw "Port $Port is occupied. Select an unused port or stop the dedicated instance first."
}
New-Item -ItemType Directory -Force $mysqlPath, $tempPath | Out-Null
if ((Test-Path -LiteralPath $dataPath) -and !(Test-Path -LiteralPath $marker)) {
    throw 'Existing datadir has no isolated test instance marker. Choose an empty WorkRoot.'
}
if (!(Test-Path -LiteralPath (Join-Path $dataPath 'mysql'))) {
    Set-Content -LiteralPath $marker -Value 'archive-rag isolated test MySQL'
    & $server --no-defaults --initialize-insecure "--basedir=$MySqlHome" "--datadir=$dataPath" --console
    if ($LASTEXITCODE -ne 0) { throw 'Isolated MySQL initialization failed.' }
}
$serverArgs = @('--no-defaults', "--basedir=`"$MySqlHome`"", "--datadir=`"$dataPath`"", "--port=$Port",
    '--bind-address=127.0.0.1', '--mysqlx=OFF', "--tmpdir=`"$tempPath`"",
    "--log-error=`"$mysqlPath\server.log`"", "--pid-file=`"$pidPath`"")
$process = Start-Process -FilePath $server -ArgumentList $serverArgs -PassThru -WindowStyle Hidden
for ($attempt = 0; $attempt -lt 30; $attempt++) {
    & $client --protocol=TCP --host=127.0.0.1 "--port=$Port" --user=root ping 2>$null | Out-Null
    if ($LASTEXITCODE -eq 0) {
        $env:MYSQL_TEST_URL = "jdbc:mysql://127.0.0.1:$Port/"
        $env:MYSQL_TEST_USER = 'root'
        $env:MYSQL_TEST_PASSWORD = ''
        $activePid = (Get-Content -LiteralPath $pidPath -Raw).Trim()
        Write-Output "Started isolated test MySQL with PID $activePid."
        Write-Output "MYSQL_TEST_URL=$env:MYSQL_TEST_URL"
        return
    }
    if ($process.HasExited -and !(Test-Path -LiteralPath $pidPath)) {
        throw "MySQL exited. Check $mysqlPath\server.log"
    }
    Start-Sleep -Seconds 1
}
throw "MySQL readiness timed out. Check $mysqlPath\server.log"
