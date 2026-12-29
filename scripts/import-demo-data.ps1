param(
 [string]$ApiRoot='http://127.0.0.1:8080/api/v1',
 [string]$Username='demo.archive',
 [string]$Password='password',
 [string]$ArchiveDirectory=(Join-Path $PSScriptRoot 'demo-data\archives'),
 [switch]$SubmitAndApprove
)
$ErrorActionPreference='Stop'
$loginBody=@{username=$Username;password=$Password}|ConvertTo-Json -Compress
$login=Invoke-RestMethod -Uri "$ApiRoot/auth/login" -Method Post -ContentType 'application/json' -Body $loginBody
$token=$login.data.accessToken
$headers=@{Authorization="Bearer $token"}
$existing=(Invoke-RestMethod -Uri "$ApiRoot/archives?page=0&size=100" -Headers $headers).data.records
foreach($file in Get-ChildItem -LiteralPath $ArchiveDirectory -Filter 'SYN-*.txt'|Sort-Object Name){
 $title=(Get-Content -LiteralPath $file.FullName -TotalCount 1)-replace '^档案标题：',''
 if(@($existing|Where-Object {$_.title -eq $title}).Count -gt 0){continue}
 $created=Invoke-RestMethod -Uri "$ApiRoot/archives" -Method Post -Headers $headers -ContentType 'application/json' -Body (@{title=$title;description='完全虚构的毕业设计演示档案；不含现实企业或个人资料。';category='合成演示'}|ConvertTo-Json -Compress)
 $archiveId=[long]$created.data.id
 $form=[System.Net.Http.MultipartFormDataContent]::new()
 $bytes=[IO.File]::ReadAllBytes($file.FullName)
 $content=[System.Net.Http.ByteArrayContent]::new($bytes)
 $content.Headers.ContentType=[System.Net.Http.Headers.MediaTypeHeaderValue]::Parse('text/plain')
 $form.Add($content,'file',$file.Name)
 $client=[System.Net.Http.HttpClient]::new()
 $client.DefaultRequestHeaders.Authorization=[System.Net.Http.Headers.AuthenticationHeaderValue]::new('Bearer',$token)
 try {$response=$client.PostAsync("$ApiRoot/archives/$archiveId/versions",$form).GetAwaiter().GetResult();if(!$response.IsSuccessStatusCode){throw "Upload failed for $($file.Name): $([int]$response.StatusCode)"}} finally {$client.Dispose();$form.Dispose();$content.Dispose()}
 if($SubmitAndApprove){$detail=Invoke-RestMethod -Uri "$ApiRoot/archives/$archiveId" -Headers $headers;$versionId=[long]$detail.data.versions[0].id;Invoke-RestMethod -Uri "$ApiRoot/archives/$archiveId/submit-review" -Method Post -Headers $headers|Out-Null;Invoke-RestMethod -Uri "$ApiRoot/archives/$archiveId/approve?versionId=$versionId" -Method Post -Headers $headers|Out-Null}
 Write-Output "Imported $($file.Name) as archive $archiveId"
}
