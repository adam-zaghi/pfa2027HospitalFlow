param(
    [ValidateRange(0, 86400)]
    [int]$DurationSeconds = 0,
    [string]$SimulatorStatePath = ''
)

$ErrorActionPreference = 'Stop'
$projectRoot = (Resolve-Path (Join-Path $PSScriptRoot '..')).Path
$envFile = Join-Path $projectRoot '.env'
$composeFile = Join-Path $projectRoot 'infrastructure\docker-compose.yml'
$backendDirectory = Join-Path $projectRoot 'backend'
$frontendDirectory = Join-Path $projectRoot 'frontend'
$python = Join-Path $projectRoot '.venv\Scripts\python.exe'
$logDirectory = Join-Path $projectRoot '.local-run'
$statePath = if ($SimulatorStatePath) {
    [System.IO.Path]::GetFullPath((Join-Path $projectRoot $SimulatorStatePath))
} else {
    Join-Path $projectRoot 'python\simulator\.simulator-demo-state.json'
}

foreach ($required in @($envFile, $composeFile, $python, (Join-Path $frontendDirectory 'node_modules'))) {
    if (-not (Test-Path -LiteralPath $required)) {
        throw "Prérequis absent : $required. Consultez docs/presentation-realisation.md."
    }
}

$maven = Join-Path $backendDirectory 'mvnw.cmd'
if (-not (Test-Path -LiteralPath $maven)) { throw "Maven Wrapper introuvable : $maven" }
$npm = (Get-Command npm.cmd -ErrorAction Stop).Source
$null = Get-Command docker -ErrorAction Stop

foreach ($port in @(8080, 8082, 8083, 8084, 4200)) {
    if (Get-NetTCPConnection -LocalPort $port -State Listen -ErrorAction SilentlyContinue) {
        throw "Le port $port est déjà utilisé. Arrêtez cette instance avant de lancer HospitalFlow."
    }
}

Get-Content -LiteralPath $envFile | Where-Object { $_ -match '^\s*[^#].*=' } | ForEach-Object {
    $name, $value = $_ -split '=', 2
    Set-Item -Path "Env:$name" -Value $value
}
$env:SPRING_PROFILES_ACTIVE = 'local'
$env:KAFKA_BOOTSTRAP_SERVERS = '127.0.0.1:9092'
$env:PYTHONPATH = Join-Path $projectRoot 'python\simulator'
$env:SIMULATOR_STATE_PATH = $statePath
$env:ACTIVITY_SERVICE_URL = 'http://localhost:8084'
if (-not $env:FORECAST_INTERNAL_TOKEN) {
    $env:FORECAST_INTERNAL_TOKEN = [guid]::NewGuid().ToString('N')
}

$compose = @('compose', '--env-file', $envFile, '--project-directory', $projectRoot, '-f', $composeFile)
& docker @compose config --quiet
if ($LASTEXITCODE -ne 0) { throw 'Configuration Docker Compose invalide.' }
& docker @compose ps --status running --services | Out-Null
if ($LASTEXITCODE -ne 0) { throw 'Docker Desktop doit être démarré.' }

New-Item -ItemType Directory -Path $logDirectory -Force | Out-Null
$started = [System.Collections.Generic.List[object]]::new()

function Start-LoggedProcess {
    param([string]$Name, [string]$FilePath, [string[]]$Arguments, [string]$Directory)
    $output = Join-Path $logDirectory "$Name.log"
    $errors = Join-Path $logDirectory "$Name-error.log"
    $options = @{
        FilePath = $FilePath
        ArgumentList = $Arguments
        WorkingDirectory = $Directory
        WindowStyle = 'Hidden'
        PassThru = $true
        RedirectStandardOutput = $output
        RedirectStandardError = $errors
    }
    $process = Start-Process @options
    $started.Add([pscustomobject]@{ Name = $Name; Process = $process; Output = $output; Errors = $errors })
    Write-Host "Démarrage de $Name (PID $($process.Id))..."
    return $process
}

function Wait-Http {
    param([string]$Name, [string]$Url, [System.Diagnostics.Process]$Process)
    for ($attempt = 0; $attempt -lt 45; $attempt++) {
        try {
            $response = Invoke-WebRequest -UseBasicParsing -Uri $Url -TimeoutSec 2
            if ($response.StatusCode -eq 200) { Write-Host "$Name prêt : $Url"; return }
        } catch { }
        if ($Process.HasExited) { throw "$Name s'est arrêté. Consultez .local-run/$Name-error.log et $Name.log." }
        Start-Sleep -Seconds 2
    }
    throw "$Name ne répond pas. Consultez .local-run/$Name-error.log et $Name.log."
}

function Test-StateAlignment {
    if (-not (Test-Path -LiteralPath $statePath)) { return $false }
    $saved = Get-Content -LiteralPath $statePath -Raw -Encoding UTF8 | ConvertFrom-Json
    $current = (Invoke-RestMethod 'http://localhost:8080/api/dashboard' -TimeoutSec 5).services
    if (@($current).Count -ne 3) { return $false }
    foreach ($code in @('MED', 'SUR', 'PED')) {
        $row = @($current | Where-Object { $_.serviceCode -eq $code })
        $source = $saved.services.$code
        if ($row.Count -ne 1 -or $null -eq $source -or
                $row[0].lastSequence -ne $source.sequence -or
                $row[0].occupiedBeds -ne @($source.activeStayIds).Count) { return $false }
    }
    return $true
}

function Stop-ProcessTree {
    param([string]$Name)
    $entry = $started | Where-Object { $_.Name -eq $Name } | Select-Object -First 1
    if ($null -eq $entry) { return }
    if (-not $entry.Process.HasExited) {
        & taskkill.exe /PID $entry.Process.Id /T /F 2>$null | Out-Null
        Write-Host "$Name arrêté."
    }
}

try {
    & docker @compose up -d postgres kafka-topics-init
    if ($LASTEXITCODE -ne 0) { throw 'Impossible de démarrer PostgreSQL ou Kafka.' }

    $reference = Start-LoggedProcess 'reference-service' $maven @('-pl', 'reference-service', 'spring-boot:run') $backendDirectory
    Wait-Http 'reference-service' 'http://localhost:8082/actuator/health' $reference
    $quality = Start-LoggedProcess 'quality-service' $maven @('-pl', 'quality-service', 'spring-boot:run') $backendDirectory
    Wait-Http 'quality-service' 'http://localhost:8083/actuator/health' $quality
    $activity = Start-LoggedProcess 'activity-service' $maven @('-pl', 'activity-service', 'spring-boot:run') $backendDirectory
    Wait-Http 'activity-service' 'http://localhost:8084/actuator/health' $activity
    $gateway = Start-LoggedProcess 'api-gateway' $maven @('-pl', 'api-gateway', 'spring-boot:run') $backendDirectory
    Wait-Http 'api-gateway' 'http://localhost:8080/actuator/health' $gateway

    $states = (Invoke-RestMethod 'http://localhost:8080/api/dashboard' -TimeoutSec 5).services
    if (-not (Test-Path -LiteralPath $statePath) -and @($states).Count -eq 3) {
        & (Join-Path $projectRoot 'python\simulator\prepare_demo_state.ps1') -OutputPath $statePath
        if (-not (Test-Path -LiteralPath $statePath)) { throw 'État du simulateur non créé.' }
    }
    if (Test-Path -LiteralPath $statePath) {
        if (-not (Test-StateAlignment)) {
            throw "L'état du simulateur ne correspond pas à hf_activity : $statePath. Créez un nouveau fichier avec prepare_demo_state.ps1 -OutputPath puis passez-le avec -SimulatorStatePath."
        }
    } elseif (@($states).Count -ne 0) {
        throw 'Initialisation partielle des services : préparez un état de simulateur cohérent.'
    }

    $angular = Start-LoggedProcess 'angular' $npm @('run', 'start', '--', '--host', 'localhost') $frontendDirectory
    Wait-Http 'Angular' 'http://localhost:4200/' $angular
    $simulator = Start-LoggedProcess 'simulator' $python @('-m', 'simulator.main') $projectRoot
    if ($simulator.HasExited) { throw 'Le simulateur s’est arrêté. Consultez .local-run/simulator-error.log.' }
    $forecast = Start-LoggedProcess 'forecast-service' $python @((Join-Path $projectRoot 'python\forecast-service\main.py')) $projectRoot
    if ($forecast.HasExited) { throw 'Le service de prévision s’est arrêté. Consultez .local-run/forecast-service-error.log.' }

    Write-Host ''
    Write-Host 'HospitalFlow est prêt : http://localhost:4200/'
    Write-Host 'Les journaux sont dans .local-run/.'
    if ($DurationSeconds -gt 0) {
        Write-Host "Arrêt automatique dans $DurationSeconds secondes."
        Start-Sleep -Seconds $DurationSeconds
    } else {
        Read-Host 'Appuyez sur Entrée après votre démonstration pour tout arrêter' | Out-Null
    }
} finally {
    Write-Host 'Arrêt de HospitalFlow...'
    Stop-ProcessTree 'forecast-service'
    Stop-ProcessTree 'simulator'
    if (Test-Path -LiteralPath $statePath) {
        for ($attempt = 0; $attempt -lt 15; $attempt++) {
            try { if (Test-StateAlignment) { break } } catch { }
            Start-Sleep -Seconds 1
        }
        try {
            if (-not (Test-StateAlignment)) { Write-Warning 'Les séquences du simulateur et de l’activité diffèrent ; consultez les journaux avant le prochain lancement.' }
        } catch { }
    }
    foreach ($name in @('angular', 'api-gateway', 'activity-service', 'quality-service', 'reference-service')) {
        Stop-ProcessTree $name
    }
    & docker @compose stop kafka postgres | Out-Null
    Write-Host 'Kafka et PostgreSQL arrêtés. Les volumes sont conservés.'
    Write-Host 'Arrêt terminé.'
}
