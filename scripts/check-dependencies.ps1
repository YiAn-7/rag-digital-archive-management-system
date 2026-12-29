$ErrorActionPreference = 'Stop'
$projectRoot = Split-Path -Parent $PSScriptRoot
$composeFile = Join-Path $projectRoot 'deploy\compose.yaml'
$docker = Get-Command docker -ErrorAction SilentlyContinue
$ready = $true

if ($null -eq $docker) {
    Write-Output 'Docker: unavailable (install/start Docker Desktop to run Redis and Milvus).'
    $ready = $false
} else {
    & $docker.Source compose -f $composeFile config --quiet
    if ($LASTEXITCODE -ne 0) { throw 'Compose configuration is invalid.' }
    Write-Output 'Docker Compose configuration: valid.'
}

foreach ($dependency in @(@{ Name = 'Redis'; Port = 6379 }, @{ Name = 'Milvus'; Port = 19530 })) {
    $available = Test-NetConnection 127.0.0.1 -Port $dependency.Port -InformationLevel Quiet -WarningAction SilentlyContinue
    if ($available) {
        Write-Output "$($dependency.Name): ready on 127.0.0.1:$($dependency.Port)."
    } else {
        Write-Output "$($dependency.Name): unavailable on 127.0.0.1:$($dependency.Port)."
        $ready = $false
    }
}

if (!$ready) { exit 1 }
Write-Output 'Local vector-index dependencies are ready.'
