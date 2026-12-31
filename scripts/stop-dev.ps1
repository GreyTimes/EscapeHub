
[CmdletBinding()]
param()

$ErrorActionPreference = 'Stop'

$Root = (Resolve-Path (Join-Path $PSScriptRoot '..')).Path
$StateDir = Join-Path $env:LOCALAPPDATA 'EscapeHub\dev'
$StateFile = Join-Path $StateDir 'processes.json'

Write-Host ''
Write-Host '======================================' -ForegroundColor Cyan
Write-Host '          ESCAPEHUB SHUTDOWN' -ForegroundColor Cyan
Write-Host '======================================' -ForegroundColor Cyan

if (-not (Test-Path $StateFile)) {
    Write-Host 'No launcher process state found. Nothing to stop.' -ForegroundColor Yellow
    exit 0
}

$state = Get-Content $StateFile -Raw | ConvertFrom-Json

if ($state.root -ne $Root) {
    throw 'The launcher state belongs to a different project directory.'
}

function Stop-ManagedProcess {
    param(
        [string]$Name,
        $Entry
    )

    if (-not $Entry -or -not $Entry.pid) {
        return
    }

    $processInfo = Get-CimInstance Win32_Process `
        -Filter "ProcessId = $($Entry.pid)" `
        -ErrorAction SilentlyContinue

    if (-not $processInfo) {
        Write-Host "$Name is already stopped." -ForegroundColor DarkGray
        return
    }

    if (-not $processInfo.CommandLine.Contains($Entry.marker)) {
        Write-Warning "PID $($Entry.pid) does not match the expected $Name process. Leaving it untouched."
        return
    }

    Write-Host "Stopping $Name (PID $($Entry.pid))..." -ForegroundColor Cyan

    & taskkill.exe /PID $Entry.pid /T /F | Out-Null

    if ($LASTEXITCODE -eq 0) {
        Write-Host "$Name stopped." -ForegroundColor Green
    }
    else {
        Write-Warning "Could not stop $Name. Check Task Manager."
    }
}

# Stop the frontend before the backend.
Stop-ManagedProcess -Name 'React frontend' -Entry $state.frontend
Stop-ManagedProcess -Name 'Spring Boot backend' -Entry $state.backend

# Stop PostgreSQL only when this launcher started it.
# The persistent Docker volume is retained.
if ($state.postgresStartedByLauncher) {
    Write-Host "`nStopping PostgreSQL..." -ForegroundColor Cyan

    & docker compose stop postgres

    if ($LASTEXITCODE -eq 0) {
        Write-Host 'PostgreSQL stopped. Database data is preserved.' -ForegroundColor Green
    }
    else {
        Write-Warning 'PostgreSQL could not be stopped through Docker Compose.'
    }
}
else {
    Write-Host "`nPostgreSQL was already running before this launcher. Leaving it running." -ForegroundColor DarkGray
}

Remove-Item $StateFile -Force

Write-Host ''
Write-Host 'EscapeHub shutdown completed.' -ForegroundColor Green
