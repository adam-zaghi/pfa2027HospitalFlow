param(
    [Parameter(Mandatory = $true)]
    [string]$RunId,
    [string]$GitHubRepository = 'elarabisamir/pfa2027HospitalFlow',
    [switch]$WithSimulator,
    [switch]$VerifyOnly
)

$ErrorActionPreference = 'Stop'
$projectRoot = (Resolve-Path (Join-Path $PSScriptRoot '..')).Path
Push-Location $projectRoot
try {
    foreach ($command in @('git', 'gh', 'docker')) {
        if (-not (Get-Command $command -ErrorAction SilentlyContinue)) {
            throw "Commande introuvable : $command"
        }
    }
    $head = (& git rev-parse HEAD).Trim()
    if ($LASTEXITCODE -ne 0) { throw 'Impossible de lire le commit Git.' }
    $changes = @(& git status --porcelain --untracked-files=all)
    if ($LASTEXITCODE -ne 0) { throw 'Impossible de vérifier le clone Git.' }
    if ($changes.Count -gt 0) { throw 'Le clone contient des modifications non enregistrées. Utilisez un clone propre.' }

    $runJson = & gh run view $RunId --repo $GitHubRepository --json status,conclusion,headSha,workflowName
    if ($LASTEXITCODE -ne 0) { throw 'Impossible de lire le résultat GitHub Actions.' }
    $run = $runJson | ConvertFrom-Json
    if ($run.workflowName -ne 'CI' -or $run.status -ne 'completed' -or $run.conclusion -ne 'success') {
        throw 'Le pipeline CI indiqué doit être terminé avec succès.'
    }
    if ($run.headSha -ne $head) { throw 'Le commit testé par la CI ne correspond pas au clone local.' }

    if (-not (Test-Path -LiteralPath '.env')) { throw 'Le fichier local .env est absent ; voir docs/devops/GUIDE_DEVOPS.md.' }
    if (-not $env:FORECAST_INTERNAL_TOKEN) { $env:FORECAST_INTERNAL_TOKEN = [guid]::NewGuid().ToString('N') }
    $compose = @('compose', '--env-file', '.env', '--project-directory', '.', '-f', 'infrastructure/docker-compose.yml', '-f', 'infrastructure/docker-compose.apps.yml')
    if ($WithSimulator) { $compose += @('--profile', 'simulation') }
    & docker @compose config --quiet
    if ($LASTEXITCODE -ne 0) { throw 'Configuration Docker Compose invalide.' }
    Write-Host "CI verte pour le commit $head dans $GitHubRepository."
    if ($VerifyOnly) { Write-Host 'Vérification terminée : aucun conteneur démarré.'; return }

    & docker @compose up -d --build
    if ($LASTEXITCODE -ne 0) { throw 'Échec du démarrage Docker Compose ; consulter les journaux.' }
    Write-Host 'HospitalFlow : http://localhost:4200/ — vérifier le démarrage avec docker compose ps.'
    Write-Host 'Les volumes existants sont conservés.'
} finally {
    Pop-Location
}
