
[CmdletBinding()]
param()

$ErrorActionPreference = 'Stop'

$Root = (Resolve-Path (Join-Path $PSScriptRoot '..')).Path
$FrontendDir = Join-Path $Root 'frontend'
$GradleWrapper = Join-Path $Root 'gradlew.bat'
$EnvFile = Join-Path $Root '.env'

$StateDir = Join-Path $env:LOCALAPPDATA 'EscapeHub\dev'
$StateFile = Join-Path $StateDir 'processes.json'
$LogDir = Join-Path $StateDir 'logs'

$BackendUrl = 'http://localhost:8080/api/v1/health'
$FrontendUrl = 'http://localhost:5173/'

$script:State = [ordered]@{
    root = $Root
    backend = $null
    frontend = $null
    postgresStartedByLauncher = $false
    startedAt = [DateTimeOffset]::Now.ToString('o')
}

function Save-State {
    $script:State |
        ConvertTo-Json -Depth 5 |
        Set-Content -Path $StateFile -Encoding UTF8
}

function Test-PortListening {
    param([int]$Port)

    $listener = Get-NetTCPConnection `
        -State Listen `
        -LocalPort $Port `
        -ErrorAction SilentlyContinue |
        Select-Object -First 1

    return ($null -ne $listener)
}

function Wait-ForPostgres {
    param(
        [string]$ContainerId,
        [int]$TimeoutSeconds = 90
    )

    Write-Host 'Waiting for PostgreSQL health check...' -ForegroundColor Cyan

    $deadline = (Get-Date).AddSeconds($TimeoutSeconds)

    while ((Get-Date) -lt $deadline) {
        $health = & docker inspect `
            --format '{{.State.Health.Status}}' `
            $ContainerId 2>$null

        if ($LASTEXITCODE -ne 0) {
            throw 'Unable to inspect the PostgreSQL container.'
        }

        $health = "$health".Trim()

        if ($health -eq 'healthy') {
            Write-Host 'PostgreSQL is ready.' -ForegroundColor Green
            return
        }

        if ($health -eq 'unhealthy') {
            throw 'PostgreSQL health check reported unhealthy.'
        }

        Start-Sleep -Seconds 2
    }

    throw "PostgreSQL did not become healthy within $TimeoutSeconds seconds."
}

function Wait-ForHttp {
    param(
        [string]$Url,
        [int]$ProcessId,
        [string]$ServiceName,
        [int]$TimeoutSeconds = 120
    )

    Write-Host "Waiting for $ServiceName..." -ForegroundColor Cyan

    $deadline = (Get-Date).AddSeconds($TimeoutSeconds)

    while ((Get-Date) -lt $deadline) {
        if (-not (Get-Process -Id $ProcessId -ErrorAction SilentlyContinue)) {
            throw "$ServiceName process exited before becoming ready."
        }

        try {
            $response = Invoke-WebRequest `
                -Uri $Url `
                -Method Get `
                -TimeoutSec 3 `
                -UseBasicParsing

            if ($response.StatusCode -ge 200 -and $response.StatusCode -lt 300) {
                Write-Host "$ServiceName is ready." -ForegroundColor Green
                return
            }
        }
        catch {
            # The service may still be starting.
        }

        Start-Sleep -Seconds 2
    }

    throw "$ServiceName did not become ready within $TimeoutSeconds seconds."
}

function Show-LogTail {
    param([string]$Path)

    if (Test-Path $Path) {
        Write-Host "`nLast log entries from ${Path}:" -ForegroundColor Yellow
        Get-Content $Path -Tail 50
    }
}

try {
    Write-Host ''
    Write-Host '======================================' -ForegroundColor Cyan
    Write-Host '          ESCAPEHUB STARTUP' -ForegroundColor Cyan
    Write-Host '======================================' -ForegroundColor Cyan

    # Check project configuration.
    if (-not (Test-Path $EnvFile)) {
        throw 'Root .env is missing. Copy .env.example to .env and configure it first.'
    }

    if (-not (Test-Path $GradleWrapper)) {
        throw 'gradlew.bat was not found in the repository root.'
    }

    if (-not (Test-Path (Join-Path $FrontendDir 'package.json'))) {
        throw 'Frontend package.json was not found.'
    }

    $envContent = Get-Content $EnvFile -Raw

    if ($envContent -notmatch '(?m)^\s*VITE_API_BASE_URL\s*=') {
        throw 'VITE_API_BASE_URL is missing from the root .env file.'
    }

    foreach ($command in @('docker', 'java', 'node', 'npm.cmd')) {
        if (-not (Get-Command $command -ErrorAction SilentlyContinue)) {
            throw "Required command '$command' was not found in PATH."
        }
    }

    # Prevent accidentally starting duplicate application instances.
    if (Test-Path $StateFile) {
        $previousState = Get-Content $StateFile -Raw | ConvertFrom-Json

        $existingProcesses = @(
            $previousState.backend
            $previousState.frontend
        ) | Where-Object {
            $_ -and $_.pid -and
            (Get-Process -Id $_.pid -ErrorAction SilentlyContinue)
        }

        if ($existingProcesses.Count -gt 0) {
            throw 'EscapeHub appears to be running already. Use scripts/stop-dev.ps1 first.'
        }

        Remove-Item $StateFile -Force
    }

    # Application ports must be available.
    foreach ($port in @(8080, 5173)) {
        if (Test-PortListening -Port $port) {
            throw "Port $port is already occupied. Stop the existing service before launching EscapeHub."
        }
    }

    # Prepare logs and state storage outside the repository.
    New-Item -ItemType Directory -Force $StateDir | Out-Null
    New-Item -ItemType Directory -Force $LogDir | Out-Null

    $BackendOut = Join-Path $LogDir 'backend.stdout.log'
    $BackendErr = Join-Path $LogDir 'backend.stderr.log'
    $FrontendOut = Join-Path $LogDir 'frontend.stdout.log'
    $FrontendErr = Join-Path $LogDir 'frontend.stderr.log'

    # Validate Compose configuration.
    Write-Host "`nChecking Docker Compose configuration..." -ForegroundColor Cyan

    & docker compose config --quiet

    if ($LASTEXITCODE -ne 0) {
        throw 'Docker Compose configuration is invalid.'
    }

    # Install frontend dependencies on a clean clone.
    Push-Location $FrontendDir

    try {
        if (-not (Test-Path (Join-Path $FrontendDir 'node_modules'))) {
            Write-Host "`nInstalling frontend dependencies..." -ForegroundColor Cyan

            if (Test-Path (Join-Path $FrontendDir 'package-lock.json')) {
                & npm.cmd ci
            }
            else {
                & npm.cmd install
            }

            if ($LASTEXITCODE -ne 0) {
                throw 'Frontend dependency installation failed.'
            }
        }
    }
    finally {
        Pop-Location
    }

    # Determine whether PostgreSQL was already running.
    $existingContainers = @(
        & docker compose ps --status running -q postgres
    )

    $postgresWasRunning = @(
        $existingContainers | Where-Object { "$_".Trim() }
    ).Count -gt 0

    # Start PostgreSQL using the existing Compose configuration.
    Write-Host "`nStarting PostgreSQL..." -ForegroundColor Cyan

    & docker compose up -d postgres

    if ($LASTEXITCODE -ne 0) {
        throw 'Failed to start PostgreSQL through Docker Compose.'
    }

    $script:State.postgresStartedByLauncher = -not $postgresWasRunning
    Save-State

    $containerId = & docker compose ps -q postgres
    $containerId = "$containerId".Trim()

    if (-not $containerId) {
        throw 'PostgreSQL container ID could not be determined.'
    }

    Wait-ForPostgres -ContainerId $containerId

    # Start Spring Boot.
    Write-Host "`nStarting Spring Boot backend..." -ForegroundColor Cyan

    Remove-Item $BackendOut, $BackendErr -Force -ErrorAction SilentlyContinue

    $backendArguments = '/d /s /c ""{0}" bootRun --args=--spring.profiles.active=dev"' -f $GradleWrapper

    $backendProcess = Start-Process `
        -FilePath $env:ComSpec `
        -ArgumentList $backendArguments `
        -WorkingDirectory $Root `
        -WindowStyle Hidden `
        -RedirectStandardOutput $BackendOut `
        -RedirectStandardError $BackendErr `
        -PassThru

    $script:State.backend = [ordered]@{
        pid = $backendProcess.Id
        marker = 'gradlew.bat'
    }

    Save-State

    Wait-ForHttp `
        -Url $BackendUrl `
        -ProcessId $backendProcess.Id `
        -ServiceName 'Spring Boot backend' `
        -TimeoutSeconds 180

    # Start React/Vite.
    Write-Host "`nStarting React frontend..." -ForegroundColor Cyan

    Remove-Item $FrontendOut, $FrontendErr -Force -ErrorAction SilentlyContinue

    $frontendArguments = '/d /s /c "npm.cmd run dev -- --host localhost --port 5173 --strictPort"'

    $frontendProcess = Start-Process `
        -FilePath $env:ComSpec `
        -ArgumentList $frontendArguments `
        -WorkingDirectory $FrontendDir `
        -WindowStyle Hidden `
        -RedirectStandardOutput $FrontendOut `
        -RedirectStandardError $FrontendErr `
        -PassThru

    $script:State.frontend = [ordered]@{
        pid = $frontendProcess.Id
        marker = 'npm.cmd run dev'
    }

    Save-State

    Wait-ForHttp `
        -Url $FrontendUrl `
        -ProcessId $frontendProcess.Id `
        -ServiceName 'React frontend' `
        -TimeoutSeconds 90

    Write-Host ''
    Write-Host '======================================' -ForegroundColor Green
    Write-Host '       ESCAPEHUB IS RUNNING' -ForegroundColor Green
    Write-Host '======================================' -ForegroundColor Green

    Write-Host 'Frontend:  http://localhost:5173' -ForegroundColor White
    Write-Host 'Backend:   http://localhost:8080' -ForegroundColor White
    Write-Host 'Health:    http://localhost:8080/api/v1/health' -ForegroundColor White
    Write-Host 'Database:  PostgreSQL on localhost' -ForegroundColor White

    Write-Host "`nOpen the frontend in your browser." -ForegroundColor Cyan
    Write-Host "Stop everything with: .\scripts\stop-dev.ps1" -ForegroundColor Cyan

    Write-Host "`nLogs: $LogDir" -ForegroundColor DarkGray
}
catch {
    Write-Host ''
    Write-Host "STARTUP FAILED: $($_.Exception.Message)" -ForegroundColor Red

    Show-LogTail -Path $BackendOut
    Show-LogTail -Path $BackendErr
    Show-LogTail -Path $FrontendOut
    Show-LogTail -Path $FrontendErr

    if (Test-Path $StateFile) {
        Write-Host "`nRun .\scripts\stop-dev.ps1 to clean up services started by the launcher." -ForegroundColor Yellow
    }

    exit 1
}
