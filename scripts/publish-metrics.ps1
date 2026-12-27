$ErrorActionPreference='Stop'
Push-Location "$PSScriptRoot/../backend"
try {
    $data=[ordered]@{}
    foreach($corpus in 'orders','backend'){
        $rows=@()
        foreach($line in Get-Content "target/$corpus-metrics.md"){
            if($line -notmatch '^\| (GRAPH|HYBRID|VECTOR|KEYWORD) '){continue}
            $cols=$line.Split('|')
            $rows+=[ordered]@{
                mode=$cols[1].Trim()
                precision=[double]$cols[2]
                recall=[double]$cols[3]
                mrr=[double]$cols[4]
                ndcg=[double]$cols[5]
                abstained=[int]$cols[6]
                median=[double]$cols[7]
                p95=[double]$cols[8]
            }
        }
        if($rows.Count -ne 4){throw 'Run the evaluation suite first'}
        $data[$corpus]=$rows
    }
    [IO.File]::WriteAllText((Join-Path $PWD 'src/main/resources/evaluation.json'),($data | ConvertTo-Json -Depth 6))
} finally { Pop-Location }