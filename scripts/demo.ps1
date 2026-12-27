$ErrorActionPreference = 'Stop'
$target="$PSScriptRoot/../.cache/fixture"
if (Test-Path "$target/.git/refs/heads/main") { return }
$null=New-Item -ItemType Directory -Force $target
Copy-Item "$PSScriptRoot/../demo-repository/src","$PSScriptRoot/../demo-repository/test" -Destination $target -Recurse -Force
Push-Location $target
try {

    git init -b main
    if ($LASTEXITCODE) { throw 'Could not initialize fixture' }
    git add -- src test
    if ($LASTEXITCODE) { throw 'Could not stage fixture' }
    git -c user.name=CodeX-Ray -c user.email=demo@example.org commit -m "Order fixture"
    if ($LASTEXITCODE) { throw 'Could not commit fixture' }
} finally { Pop-Location }
