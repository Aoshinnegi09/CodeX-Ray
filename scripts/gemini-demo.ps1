param([switch]$ConfirmedFreeProject,[switch]$Study)
$ErrorActionPreference='Stop'
Push-Location "$PSScriptRoot/.."
$names=@('GEMINI_API_KEY','RAY_CHAT_MODEL','RAY_EMBEDDING_MODEL')
$saved=@{}
foreach($name in $names){$saved[$name]=[Environment]::GetEnvironmentVariable($name,'Process')}
try {
    $env:GEMINI_API_KEY=$null
    $report='backend/target/surefire-reports/TEST-dev.codexray.ProviderTest.xml'
    if(!(Test-Path $report)){throw 'Run scripts/test.ps1 first to resolve the application classpath.'}
    $xml=[xml](Get-Content -LiteralPath $report -Raw)
    $cp=($xml.testsuite.properties.property | Where-Object name -eq 'java.class.path').value
    if(!$cp -or $cp.Length -gt 29000){throw 'Missing or oversized Java classpath.'}
    $dir=Join-Path $PWD '.cache/gemini-demo'
    $null=New-Item -ItemType Directory -Force $dir
    javac -J-Xmx128m -proc:none -encoding UTF-8 -cp $cp -d $dir backend/src/test/java/dev/codexray/GeminiDemo.java backend/src/main/java/dev/codexray/Vectors.java backend/src/main/java/dev/codexray/Grounding.java
    if($LASTEXITCODE){throw 'Demo compilation failed.'}
    $classpath=$dir+[IO.Path]::PathSeparator+$cp
    $main='dev.codexray.GeminiDemo'
    if($Study){$main='dev.codexray.GeminiStudy'}
    java -Xmx230m -XX:ActiveProcessorCount=2 -cp $classpath $main
    if($LASTEXITCODE){throw 'Fixture integrity check failed.'}
    if(!$ConfirmedFreeProject){Write-Output 'Offline preflight passed. No network requests.';return}

    # Require a fresh, explicit confirmation per run. Never accept a key as an argument.
    $env:GEMINI_API_KEY=[Environment]::GetEnvironmentVariable('GEMINI_API_KEY','User')
    if([string]::IsNullOrWhiteSpace($env:GEMINI_API_KEY)){throw 'Windows user key is missing.'}
    $available=@(& "$PSScriptRoot/gemini-check.ps1")
    foreach($id in 'gemini-3.1-flash-lite','gemini-embedding-001'){
        if($available -notcontains "models/$id"){throw "Model unavailable: $id. No inference requested."}
    }
    $env:RAY_CHAT_MODEL='gemini-3.1-flash-lite'
    $env:RAY_EMBEDDING_MODEL='gemini-embedding-001'
    Write-Output 'Both candidate models support the required API methods. Starting the selected fixture check.'
    $ErrorActionPreference="Continue"
    $output=java -Xmx230m -XX:ActiveProcessorCount=2 -cp $classpath $main --confirmed-free-demo 2>$null
    $exit=$LASTEXITCODE
    $ErrorActionPreference="Stop"
    $output | Where-Object {$_ -match '^(STUDY |Query embedding validated|Cosine scores: validation|PASS: semantic top match|Verified explanation:|Verified quote:)'}
    if($exit){throw 'Live check failed. No automatic retry. Provider details suppressed.'}
} finally {
    foreach($name in $names){[Environment]::SetEnvironmentVariable($name,$saved[$name],'Process')}
    Pop-Location
}