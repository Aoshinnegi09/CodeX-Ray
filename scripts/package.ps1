$ErrorActionPreference='Stop'
Add-Type -AssemblyName System.IO.Compression.FileSystem
Push-Location "$PSScriptRoot/.."
try {
    $files=@(Get-ChildItem -File -Path *.md,.gitattributes,.gitignore,.env.example,docker-compose.yml)
    $files+=Get-ChildItem -File -Force -Path backend,frontend | Where-Object Name -Match '^(pom.xml|mvnw(.cmd)?|Dockerfile|.dockerignore|nginx.conf|index.html|package(-lock)?.json|tsconfig.json|vite.config.ts|journey.mjs)$'
    $files+=Get-ChildItem -Recurse -File -Force -Path backend/src,backend/.mvn,frontend/src,demo-repository/src,demo-repository/test,docs,evaluation,scripts,.github/workflows
    $path=Join-Path $PWD 'CodeX-Ray.zip'
    $release=$path
    $null=New-Item -ItemType Directory -Force .cache
    $path=Join-Path $PWD ('.cache/staging-'+[guid]::NewGuid().ToString('N')+'.zip')
    if (Test-Path $release) {
        $null=New-Item -ItemType Directory -Force .cache
        $backup=Join-Path $PWD ('.cache/CodeX-Ray-'+(Get-FileHash -LiteralPath $release).Hash+'.zip')
        if(!(Test-Path $backup)){Copy-Item -LiteralPath $release -Destination $backup}
        if((Get-FileHash $backup).Hash -ne (Get-FileHash $release).Hash){throw 'Backup verification failed'}
    }
    $hashes=@{}
    $zip=[IO.Compression.ZipFile]::Open($path,'Create')
    try {
        foreach($file in $files) {
            $name=$file.FullName.Substring($PWD.Path.Length+1).Replace('\','/')
            if($name -match '(^|/)(\.git|\.env|node_modules|target|dist|\.cache|data)(/|$)|\.(log|pem|key|db)$'){throw $name}
            if(Select-String -LiteralPath $file.FullName -Pattern 'AIza[A-Za-z0-9_-]{35}|sk-[a-zA-Z0-9_-]{25,}|gh[pousr]_[A-Za-z0-9]{30,}|github_pat_[a-zA-Z0-9_]{40,}|AKIA[A-Z0-9]{16}|-----BEGIN (RSA |EC )?PRIVATE KEY-----' -Quiet){throw "Review $name"}
            $hashes[$name]=(Get-FileHash -LiteralPath $file.FullName).Hash
            [void][IO.Compression.ZipFileExtensions]::CreateEntryFromFile($zip,$file.FullName,$name)
        }
    } finally { $zip.Dispose() }
    $zip=[IO.Compression.ZipFile]::OpenRead($path)
    try {
        if ($zip.Entries.Count -ne $hashes.Count) {throw 'Entry count mismatch'}
        foreach ($entry in $zip.Entries) {
            $stream=$entry.Open()
            try {
                if((Get-FileHash -InputStream $stream -Algorithm SHA256).Hash -ne $hashes[$entry.FullName]) { throw $entry.FullName }
            } finally { $stream.Dispose() }
        }
        "Verified $($zip.Entries.Count) files"
    } finally { $zip.Dispose() }
    Copy-Item -LiteralPath $path -Destination $release -Force
    if((Get-FileHash $release).Hash -ne (Get-FileHash $path).Hash){throw "Copy failed"}
    Get-FileHash $release
} finally { Pop-Location }