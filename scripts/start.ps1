param([switch]$Docker)
$ErrorActionPreference='Stop'
Push-Location "$PSScriptRoot/.."
try {
    if ($Docker) { docker compose --parallel 1 build
        if ($LASTEXITCODE) { throw 'Docker build failed' }
        docker compose up --no-build -d --wait --wait-timeout 210
        if ($LASTEXITCODE) { throw 'Check docker compose ps and service logs' }
        return }
    if (Test-Path .cache/run.json) { throw 'Check running processes and run stop.ps1 first' }
    Push-Location backend
    try {
        .\mvnw.cmd -B -ntp "-Dmaven.test.skip=true" package
        if ($LASTEXITCODE) { throw 'Backend packaging failed' }
        $api=Start-Process java -ArgumentList '-Xmx384m','-jar','target/codexray-0.1.0.jar' -WindowStyle Hidden -PassThru -RedirectStandardOutput ../api.log -RedirectStandardError ../api-error.log
    } finally { Pop-Location }
    $ui=Start-Process node -WorkingDirectory "$PWD/frontend" -ArgumentList 'node_modules/vite/bin/vite.js','--strictPort' -WindowStyle Hidden -PassThru -RedirectStandardOutput ui.log -RedirectStandardError ui-error.log
    $null=New-Item -ItemType Directory -Force .cache
    @($api,$ui) | ForEach-Object { @{id=$_.Id;started=$_.StartTime.Ticks.ToString()} } | ConvertTo-Json | Set-Content .cache/run.json
    Write-Output 'Starting http://127.0.0.1:5173. Check api.log and ui.log for readiness.'
} finally { Pop-Location }