Push-Location "$PSScriptRoot/../backend"
try {
    .\mvnw.cmd "-Dtest=EvaluationTest" test
    if ($LASTEXITCODE) { throw 'Evaluation failed' }
    Get-Content target/orders-metrics.md,target/backend-metrics.md
} finally { Pop-Location }