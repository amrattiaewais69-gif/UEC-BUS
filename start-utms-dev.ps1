# Start UTMS (local dev) after PC restart/login.
# - Backend: Spring Boot (dev + MySQL profiles) on http://localhost:8090
# - Frontend: Vite dev server on http://localhost:5173
# Runs both hidden (no console windows) and keeps them running.

$ErrorActionPreference = 'SilentlyContinue'
$root = Split-Path -Parent $MyInvocation.MyCommand.Path

$backendBat = Join-Path $root 'backend\run-backend-local.bat'
$frontendDir = Join-Path $root 'frontend'

# Backend (hidden)
Start-Process -FilePath 'cmd.exe' -ArgumentList @('/c', "call `"$backendBat`"") -WorkingDirectory (Join-Path $root 'backend') -WindowStyle Hidden

# Give backend a head start, then launch frontend (hidden)
Start-Sleep -Seconds 8

Start-Process -FilePath 'cmd.exe' -ArgumentList @('/c', 'npm run dev') -WorkingDirectory $frontendDir -WindowStyle Hidden
