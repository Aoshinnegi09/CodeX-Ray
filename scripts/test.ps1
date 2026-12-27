Push-Location "$PSScriptRoot/../backend"
try {
    .\mvnw.cmd -B -ntp test
    if ($LASTEXITCODE) { throw 'Backend tests failed' }
    Set-Location ../frontend
    npm.cmd run build
    if ($LASTEXITCODE) { throw 'Frontend build failed' }
} finally { Pop-Location }