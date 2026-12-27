# Run from PowerShell in a trusted checkout with Docker Desktop started.
$ErrorActionPreference='Stop'
Push-Location "$PSScriptRoot/.."
$project="rayverify"+[guid]::NewGuid().ToString("N").Substring(0,10)
$saveDb=$env:DB_PASSWORD
$saveGraph=$env:GRAPH_PASSWORD
$env:DB_PASSWORD=[guid]::NewGuid().ToString('N')
$env:GRAPH_PASSWORD=[guid]::NewGuid().ToString('N')
$savedPort=$env:RAY_FRONTEND_PORT
$env:RAY_FRONTEND_PORT='0'
$started=$false
try {
    & "$PSScriptRoot/demo.ps1"
    docker compose -p $project --parallel 1 build frontend
    if($LASTEXITCODE){throw 'Frontend image failed'}
    docker compose -p $project --parallel 1 build backend
    if($LASTEXITCODE){throw 'Backend image failed'}
    $started=$true
    docker compose -p $project up --no-build -d --wait --wait-timeout 210
    if($LASTEXITCODE){throw 'Check service readiness'}
    $endpoint=docker compose -p $project port frontend 8080
    if($endpoint -notmatch '^127\.0\.0\.1:\d+$'){throw 'Invalid local endpoint'}
    $base="http://$endpoint/api/v1"
    $body=@{login=[guid]::NewGuid().ToString();password=[guid]::NewGuid().ToString()} | ConvertTo-Json
    $session=Invoke-RestMethod "$base/register" -Method Post -ContentType application/json -Body $body
    $headers=@{Authorization="Bearer "+$session.token}
    $id=Invoke-RestMethod "$base/repos" -Method Post -Headers $headers
    for($i=0;$i -lt 35;$i++){
        Start-Sleep 2
        $state=(Invoke-RestMethod "$base/repos" -Headers $headers)[0].state
        if($state -eq 'FAILED'){throw 'Indexing failed'}
        if($state -ne 'COMPLETED'){continue}
        $probe=Invoke-RestMethod "$base/repos/$id/search?q=createOrder" -Headers $headers
        if($probe.uncertainty -match 'Neo4j \+ local'){break}
    }
    if($probe.uncertainty -notmatch 'Neo4j \+ local'){throw 'No confirmed graph neighbors'}
    $impact=Invoke-RestMethod "$base/repos/$id/impact?target=validateQuantity" -Headers $headers
    if($impact.risk -ne 'HIGH' -or 2 -notin $impact.callers.depth){throw 'Missing controller impact'}
    $report=Invoke-RestMethod "$base/repos/$id/ask" -Method Post -Headers $headers -ContentType application/json -Body '{"query":"test validateQuantity"}'
    if($report.intent -ne 'TEST' -or !$report.suggestions.Count){throw 'MCP proposal failed'}
    $thread=Invoke-RestMethod "$base/repos/$id/threads" -Method Post -Headers $headers -ContentType application/json -Body '{"title":"Review"}'
    $stream=Invoke-WebRequest "$base/repos/$id/threads/$thread/stream" -UseBasicParsing -Method Post -Headers $headers -ContentType application/json -Body '{"query":"validateQuantity"}' -TimeoutSec 60
    $content=$stream.Content
    if($content -is [byte[]]){$content=[Text.Encoding]::UTF8.GetString($content)}
    if($content -notmatch 'event:report'){throw 'Stream incomplete'}
    $other=Invoke-RestMethod "$base/register" -Method Post -ContentType application/json -Body (@{login=[guid]::NewGuid().ToString();password=[guid]::NewGuid().ToString()}|ConvertTo-Json)
    $foreign=@{Authorization="Bearer "+$other.token}
    try {
        $null=Invoke-RestMethod "$base/repos/$id/search?q=createOrder" -Headers $foreign
        throw 'Unexpected cross-workspace access'
    } catch {if([int]$_.Exception.Response.StatusCode -ne 404){throw 'Expected scoped 404'}}
    $before=$probe.commit
    docker compose -p $project stop frontend backend graph postgres
    if($LASTEXITCODE){throw 'Stop failed'}
    docker compose -p $project up --no-build -d --wait --wait-timeout 210
    if($LASTEXITCODE){throw 'Restart failed'}
    $endpoint=docker compose -p $project port frontend 8080
    if($endpoint -notmatch '^127\.0\.0\.1:\d+$'){throw 'Invalid local endpoint'}
    $base="http://$endpoint/api/v1"
    $after=Invoke-RestMethod "$base/repos/$id/search?q=createOrder" -Headers $headers
    $history=Invoke-RestMethod "$base/repos/$id/threads/$thread" -Headers $headers
    if($before -ne $after.commit -or $after.uncertainty -notmatch 'Neo4j \+ local' -or !$history.Count){throw 'Persistence failed'}
    Write-Output 'PASS cross-workspace denial, restart, persistent session, commit, graph and conversation'
    Invoke-RestMethod "$base/repos/$id" -Method Delete -Headers $headers
    Invoke-RestMethod "$base/logout" -Method Post -Headers $headers
    Write-Output 'PASS PostgreSQL index, Neo4j neighbor, two-hop impact, MCP review, SSE and deletion'
} finally {
    if($started){docker compose -p $project down --volumes}
    $env:RAY_FRONTEND_PORT=$savedPort
    $env:DB_PASSWORD=$saveDb
    $env:GRAPH_PASSWORD=$saveGraph
    Pop-Location
}