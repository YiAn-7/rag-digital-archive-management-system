param(
    [ValidateSet('Start', 'Stop')][string]$Action = 'Start',
    [string]$MySqlHome = 'D:\Mysql Install',
    [string]$WorkRoot = 'D:\archive-rag-mysql-test',
    [int]$Port = 13316,
    [ValidateRange(0, 60)][int]$StartupTimeoutSeconds = 30,
    [ValidateRange(1, 60)][int]$ShutdownTimeoutSeconds = 30
)
$ErrorActionPreference = 'Stop'
$workPath = [IO.Path]::GetFullPath($WorkRoot)
if ([IO.Path]::GetPathRoot($workPath) -ne 'D:\' -or $workPath.TrimEnd('\') -eq 'D:') {
    throw 'WorkRoot must be a dedicated directory on D:.'
}
$server = Join-Path ([IO.Path]::GetFullPath($MySqlHome)) 'bin\mysqld.exe'
$client = Join-Path ([IO.Path]::GetFullPath($MySqlHome)) 'bin\mysqladmin.exe'
$mysqlPath = Join-Path $workPath 'mysql'
$dataPath = Join-Path $mysqlPath 'data'
$tempPath = Join-Path $workPath 'tmp'
$pidPath = Join-Path $mysqlPath 'server.pid'
$marker = Join-Path $mysqlPath 'isolated-test-instance.marker'
$datadirPattern = '(?:^|\s)"?--datadir="?' + [regex]::Escape($dataPath) + '"?(?:\s|$)'
$portPattern = "(?:^|\s)--port=$Port(?:\s|$)"
$env:TEMP = $tempPath
$env:TMP = $tempPath

function Test-IsolatedProcess($Candidate) {
    return $Candidate -and $Candidate.ExecutablePath -eq $server -and
        $Candidate.CommandLine -match $datadirPattern -and $Candidate.CommandLine -match $portPattern
}

function Get-IsolatedProcesses {
    Get-CimInstance Win32_Process -Filter "name='mysqld.exe'" | Where-Object { Test-IsolatedProcess $_ }
}

function Get-InstanceState {
    $remainingPids = @(Get-IsolatedProcesses | Select-Object -ExpandProperty ProcessId) -join ','
    $listenerPids = @(Get-NetTCPConnection -LocalPort $Port -State Listen -ErrorAction SilentlyContinue |
        Select-Object -ExpandProperty OwningProcess -Unique) -join ','
    return "matching process PIDs [$remainingPids], listener PIDs [$listenerPids] on port $Port"
}

function Stop-IsolatedServer([int]$ServerPid) {
    $running = Get-CimInstance Win32_Process -Filter "ProcessId = $ServerPid"
    if (!(Test-Path -LiteralPath $marker) -or !(Test-IsolatedProcess $running)) {
        throw 'PID does not identify the dedicated isolated test server.'
    }
    & $client --no-defaults --protocol=TCP --host=127.0.0.1 "--port=$Port" --user=root `
        --connect-timeout=2 "--shutdown-timeout=$ShutdownTimeoutSeconds" shutdown
    if ($LASTEXITCODE -ne 0) { throw "Graceful shutdown failed. $(Get-InstanceState)." }
    $deadline = [DateTime]::UtcNow.AddSeconds($ShutdownTimeoutSeconds)
    do {
        $remaining = @(Get-IsolatedProcesses)
        $listener = Get-NetTCPConnection -LocalPort $Port -State Listen -ErrorAction SilentlyContinue
        if ($remaining.Count -eq 0 -and !$listener) { return }
        Start-Sleep -Milliseconds 200
    } while ([DateTime]::UtcNow -lt $deadline)
    throw "Shutdown unconfirmed after ${ShutdownTimeoutSeconds}s. $(Get-InstanceState). Check $mysqlPath\server.log and retry Stop."
}

if ($Action -eq 'Stop') {
    if (!(Test-Path -LiteralPath $pidPath)) {
        if (@(Get-IsolatedProcesses).Count -gt 0 -or
            (Get-NetTCPConnection -LocalPort $Port -State Listen -ErrorAction SilentlyContinue)) {
            throw "Stop unconfirmed because the PID file is missing. $(Get-InstanceState). Check $mysqlPath\server.log and retry Stop when the PID file is available."
        }
        Write-Output 'Isolated MySQL is already stopped. Process absence and listener release verified.'
        return
    }
    $serverPid = [int](Get-Content -LiteralPath $pidPath -Raw).Trim()
    Stop-IsolatedServer $serverPid
    Write-Output 'Stopped isolated MySQL. Process termination and listener release verified. Datadir and logs retained on D:.'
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
try {
    $deadline = [DateTime]::UtcNow.AddSeconds($StartupTimeoutSeconds)
    while ([DateTime]::UtcNow -lt $deadline) {
        & $client --no-defaults --protocol=TCP --host=127.0.0.1 "--port=$Port" --user=root --connect-timeout=2 ping 2>$null | Out-Null
        if ($LASTEXITCODE -eq 0) {
            $activePid = [int](Get-Content -LiteralPath $pidPath -Raw).Trim()
            $activeProcess = Get-CimInstance Win32_Process -Filter "ProcessId = $activePid"
            if (!(Test-IsolatedProcess $activeProcess)) { throw 'Ready listener does not match the isolated server PID.' }
            $env:MYSQL_TEST_URL = "jdbc:mysql://127.0.0.1:$Port/"
            $env:MYSQL_TEST_USER = 'root'
            $env:MYSQL_TEST_PASSWORD = ''
            Write-Output "Started isolated test MySQL with PID $activePid."
            Write-Output "MYSQL_TEST_URL=$env:MYSQL_TEST_URL"
            return
        }
        if ($process.HasExited -and !(Test-Path -LiteralPath $pidPath)) {
            throw 'MySQL exited before readiness.'
        }
        Start-Sleep -Milliseconds 200
    }
    throw "MySQL readiness timed out after ${StartupTimeoutSeconds}s."
} catch {
    $startupError = $_.Exception.Message
    $isolated = @(Get-IsolatedProcesses)
    if ($isolated.Count -gt 0) {
        try { Stop-IsolatedServer $isolated[0].ProcessId }
        catch {
            throw "Startup failed ($startupError). Cleanup unconfirmed ($($_.Exception.Message)). $(Get-InstanceState). Check $mysqlPath\server.log and retry -Action Stop with the same WorkRoot and Port."
        }
    }
    $remaining = @(Get-IsolatedProcesses)
    $listener = Get-NetTCPConnection -LocalPort $Port -State Listen -ErrorAction SilentlyContinue
    if ($remaining.Count -gt 0 -or $listener) {
        throw "Startup failed ($startupError). Cleanup unconfirmed. $(Get-InstanceState). Check $mysqlPath\server.log and retry -Action Stop with the same WorkRoot and Port."
    }
    throw "Startup failed ($startupError). Isolated process termination and listener release verified. Check $mysqlPath\server.log."
}
