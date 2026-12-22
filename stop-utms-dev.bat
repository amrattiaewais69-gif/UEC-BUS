@echo off
REM Stop UTMS (local dev) backend + frontend.

set "ROOT=%~dp0"
if "%ROOT:~-1%"=="\" set "ROOT=%ROOT:~0,-1%"

powershell -NoProfile -ExecutionPolicy Bypass -File "%ROOT%\stop-utms-dev.ps1"
echo.
pause
