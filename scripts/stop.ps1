param([switch]$Docker)
Push-Location "$PSScriptRoot/.."
try {
    if ($Docker) { docker compose down; return }
    if (!(Test-Path .cache/run.json)) { return }
    foreach ($record in (Get-Content .cache/run.json -Raw | ConvertFrom-Json)) {
        $proc=Get-Process -Id $record.id -ErrorAction SilentlyContinue
        if ($proc -and $proc.StartTime.Ticks.ToString() -eq $record.started) { Stop-Process -InputObject $proc }
    }
    Remove-Item -LiteralPath .cache/run.json
} finally { Pop-Location }