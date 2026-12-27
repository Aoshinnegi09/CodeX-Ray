param([ValidateSet('pg','graph','both')]$Store='pg')
$ErrorActionPreference='Stop'
Push-Location "$PSScriptRoot/../backend"
$env:RAY_STORE=$Store
$env:RAY_TEST_PASSWORD=[guid]::NewGuid().ToString('N')
$name='ray-verify-'+[guid]::NewGuid().ToString('N')
try {
    if ($Store -eq 'both') {
        $env:POSTGRES_PASSWORD=$env:RAY_TEST_PASSWORD
        docker run --rm -d --name "$name-pg" --memory 192m --cpus 1 -p 127.0.0.1::5432 -e POSTGRES_PASSWORD pgvector/pgvector:0.8.1-pg16 -c shared_buffers=24MB -c max_connections=12
        if ($LASTEXITCODE) {throw 'PostgreSQL unavailable'}
    }
    if ($Store -eq 'pg') {
        $port=5432
        $env:POSTGRES_PASSWORD=$env:RAY_TEST_PASSWORD
        docker run --rm -d --name $name --memory 192m --cpus 1 -p 127.0.0.1::5432 -e POSTGRES_PASSWORD pgvector/pgvector:0.8.1-pg16 -c shared_buffers=24MB -c max_connections=12
    } else {
        $port=7687
        $env:NEO4J_AUTH="neo4j/$env:RAY_TEST_PASSWORD"
        docker run --rm -d --name $name --memory 640m --cpus 1 -p 127.0.0.1::7687 -e NEO4J_AUTH -e NEO4J_dbms_usage__report_enabled=false -e NEO4J_server_memory_heap_initial__size=128m -e NEO4J_server_memory_heap_max__size=192m -e NEO4J_server_memory_pagecache_size=32m neo4j:5.26.0-community
    }
    if ($LASTEXITCODE) {throw 'Container did not start'}
    $env:RAY_PORT=(docker port $name "$port/tcp").Split(':')[-1]
    $ErrorActionPreference="Continue"
    for($i=0;$i -lt 60;$i++){
        Start-Sleep 2
        if ($Store -eq 'pg') { docker exec $name pg_isready -U postgres -h 127.0.0.1 | Out-Null; if(!$LASTEXITCODE){break} }
        elseif (docker logs $name 2>$null | Select-String 'Started\.') {break}
    }
    if($Store -eq 'both'){
        $env:RAY_BOLT=$env:RAY_PORT
        $env:RAY_PORT=(docker port "$name-pg" "5432/tcp").Split(':')[-1]
    }
    $ErrorActionPreference="Stop"
    if ($env:OS -eq 'Windows_NT') { .\mvnw.cmd -B -ntp "-Dtest=StoresIT" "-DforkCount=0" test }
    else { sh mvnw -B -ntp "-Dtest=StoresIT" "-DforkCount=0" test }
    if ($LASTEXITCODE) {throw 'Live verification failed'}
} finally {
    docker stop --time 10 $name | Out-Null
    if($Store -eq 'both'){docker stop --time 10 "$name-pg" | Out-Null}
    $env:POSTGRES_PASSWORD=$null
    $env:NEO4J_AUTH=$null
    $env:RAY_TEST_PASSWORD=$null
    Pop-Location
}