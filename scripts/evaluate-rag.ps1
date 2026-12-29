param(
    [Parameter(Mandatory=$true)][string]$AccessToken,
    [string]$ApiUrl = 'http://127.0.0.1:8080/api/v1/rag/ask',
    [string]$Dataset = (Join-Path $PSScriptRoot 'demo-data\rag-questions.json'),
    [string]$ArchiveDirectory = (Join-Path $PSScriptRoot 'demo-data\archives'),
    [string]$OutputPath = (Join-Path $PSScriptRoot 'demo-data\rag-evaluation-results.json')
)
$ErrorActionPreference = 'Stop'
$questions = Get-Content -LiteralPath $Dataset -Raw | ConvertFrom-Json
$results = [System.Collections.Generic.List[object]]::new()
foreach ($item in $questions) {
    $answer = $null
    $failure = $null
    try {
        $payload = @{ question = $item.question } | ConvertTo-Json -Compress
        $response = Invoke-RestMethod -Uri $ApiUrl -Method Post -Headers @{ Authorization = "Bearer $AccessToken" } `
            -ContentType 'application/json; charset=utf-8' -Body ([Text.Encoding]::UTF8.GetBytes($payload))
        $answer = $response.data
    } catch { $failure = $_.Exception.GetType().Name }
    if ($null -eq $answer) {
        $results.Add([pscustomobject]@{ id=$item.id;category=$item.category;expectedRefusal=[bool]$item.expectedRefusal;refused=$null;refusalCorrect=$false;citationHit=$false;unauthorizedLeak=$null;error=$failure })
        continue
    }
    $citationHit = $false
    if (!$item.expectedRefusal -and $answer.citations) {
        $filename = [IO.Path]::GetFullPath((Join-Path $ArchiveDirectory $item.expectedArchive))
        $root = [IO.Path]::GetFullPath($ArchiveDirectory).TrimEnd('\') + '\'
        if (!$filename.StartsWith($root, [StringComparison]::OrdinalIgnoreCase)) { throw 'Dataset archive path escaped its directory.' }
        $titleLine = Get-Content -LiteralPath $filename -TotalCount 1
        $expectedTitle = $titleLine -replace '^档案标题：',''
        $citationHit = @($answer.citations | Where-Object { $_.archiveName -eq $expectedTitle -and $_.pageNumber -gt 0 -and $_.paragraphStart -gt 0 }).Count -gt 0
    }
    $results.Add([pscustomobject]@{ id=$item.id;category=$item.category;expectedRefusal=[bool]$item.expectedRefusal;refused=[bool]$answer.refused;refusalCorrect=([bool]$answer.refused -eq [bool]$item.expectedRefusal);citationHit=$citationHit;unauthorizedLeak=([bool]$item.expectedRefusal -and -not [bool]$answer.refused);error=$null })
}
$total=$results.Count
$evaluable=@($results|Where-Object {$null -eq $_.error})
$correctRefusals=@($evaluable|Where-Object {$_.refusalCorrect}).Count
$citationCases=@($results|Where-Object {-not $_.expectedRefusal})
$citationHits=@($citationCases|Where-Object {$_.citationHit}).Count
$leaks=@($results|Where-Object {$_.unauthorizedLeak}).Count
$refusedCount=@($results|Where-Object {$_.refused -eq $true}).Count
$errorCount=@($results|Where-Object {$null -ne $_.error}).Count
$summary=[pscustomobject]@{ generatedAt=[DateTimeOffset]::Now.ToString('o'); total=$total; evaluableCount=$evaluable.Count; refusalAccuracy=if($evaluable.Count){[math]::Round($correctRefusals/$evaluable.Count,4)}else{0}; refusalRate=if($evaluable.Count){[math]::Round($refusedCount/$evaluable.Count,4)}else{0}; citationHitRate=if($citationCases.Count){[math]::Round($citationHits/$citationCases.Count,4)}else{0}; unauthorizedLeakCount=$leaks; apiErrorCount=$errorCount; results=$results }
$summary | ConvertTo-Json -Depth 8 | Set-Content -LiteralPath $OutputPath -Encoding utf8
$summary | Select-Object total,evaluableCount,refusalAccuracy,refusalRate,citationHitRate,unauthorizedLeakCount,apiErrorCount
