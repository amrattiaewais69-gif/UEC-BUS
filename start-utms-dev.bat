@echo off
REM Start UTMS (local dev) after PC restart/login.
REM Runs backend + frontend hidden (no windows stay open). System keeps running.
REM Backend: http://localhost:8090 (LOCAL MySQL) | Frontend: http://localhost:5173
REM
REM To auto-run on login: a Startup shortcut is already installed.
REM Manual run: double-click this file.

set "ROOT=%~dp0"
if "%ROOT:~-1%"=="\" set "ROOT=%ROOT:~0,-1%"

powershell -NoProfile -ExecutionPolicy Bypass -WindowStyle Hidden -File "%ROOT%\start-utms-dev.ps1"
exit /b 0
