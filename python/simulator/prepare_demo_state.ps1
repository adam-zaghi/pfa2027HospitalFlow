param(
    [string]$OutputPath = (Join-Path $PSScriptRoot '.simulator-demo-state.json')
)

$ErrorActionPreference = 'Stop'
$projectRoot = (Resolve-Path (Join-Path $PSScriptRoot '..\..')).Path
$destination = [System.IO.Path]::GetFullPath($OutputPath)
if (Test-Path -LiteralPath $destination) {
    throw "Le fichier $destination existe déjà. Réutilisez-le ou choisissez un autre OutputPath."
}

Get-Content (Join-Path $projectRoot '.env') | Where-Object { $_ -match '^\s*[^#].*=' } | ForEach-Object {
    $name, $value = $_ -split '=', 2
    Set-Item -Path "Env:$name" -Value $value
}

$composeFile = Join-Path $projectRoot 'infrastructure\docker-compose.yml'
$query = "SELECT COALESCE(json_agg(json_build_object('serviceCode', service_code, 'sourceId', source_id, 'openedBeds', opened_beds, 'sequence', last_sequence, 'activeStayIds', active_stay_ids::jsonb))::text, '[]') FROM app.service_state"
$rowsJson = & docker compose --project-directory $projectRoot -f $composeFile exec -T -e "PGPASSWORD=$env:POSTGRES_ACTIVITY_PASSWORD" postgres psql -U $env:POSTGRES_ACTIVITY_USER -d $env:POSTGRES_ACTIVITY_DB -At -c $query
if ($LASTEXITCODE -ne 0) { throw 'Impossible de lire les états dans hf_activity.' }
$rows = $rowsJson | ConvertFrom-Json

$services = [ordered]@{}
foreach ($code in @('MED', 'SUR', 'PED')) {
    $row = @($rows | Where-Object { $_.serviceCode -eq $code })
    if ($row.Count -ne 1 -or $row[0].sourceId -ne "SIM-$code") {
        throw "État absent ou source incompatible pour $code. Aucun fichier créé."
    }
    $services[$code] = [ordered]@{
        openedBeds = [int]$row[0].openedBeds
        activeStayIds = @($row[0].activeStayIds)
        sequence = [int]$row[0].sequence
        initialized = $true
        lastHeartbeatAt = $null
    }
}

$state = [ordered]@{ formatVersion = 1; services = $services; pendingEvents = @() }
[System.IO.File]::WriteAllText(
    $destination,
    ($state | ConvertTo-Json -Depth 8 -Compress),
    [System.Text.UTF8Encoding]::new($false)
)
Write-Output "État de démonstration créé : $destination"
$rows | Sort-Object serviceCode | ForEach-Object {
    Write-Output ("{0} : séquence {1}, {2} lits occupés" -f $_.serviceCode, $_.sequence, @($_.activeStayIds).Count)
}
