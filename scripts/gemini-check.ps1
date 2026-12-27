$ErrorActionPreference='Stop'
if (!$env:GEMINI_API_KEY) {throw 'GEMINI_API_KEY is missing in this process.'}
try {
    $catalog=Invoke-RestMethod -Uri 'https://generativelanguage.googleapis.com/v1beta/models?pageSize=1000' -Headers @{'x-goog-api-key'=$env:GEMINI_API_KEY} -TimeoutSec 12 -MaximumRedirection 0
} catch {throw 'Model discovery failed. Check account access, network and quota.'}
$catalog.models | Where-Object {
    ($_.name -match '^models/gemini-[0-9.]+-flash-lite$' -and $_.supportedGenerationMethods -contains 'generateContent') -or
    ($_.name -match '^models/gemini-embedding-[0-9]+$' -and $_.supportedGenerationMethods -contains 'embedContent')
} | Select-Object -ExpandProperty name
Write-Output 'Discovery only. Confirm the project is on the free tier before enabling inference.'