$ErrorActionPreference='Stop'
& "$PSScriptRoot/demo.ps1"
Push-Location "$PSScriptRoot/../frontend"
try {
    npm.cmd ci
    if ($LASTEXITCODE) { throw 'npm installation failed' }
} finally { Pop-Location }