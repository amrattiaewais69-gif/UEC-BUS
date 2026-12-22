@echo off
REM UTMS backend against LOCAL MySQL (dev profile + seed). Double-click to run.
REM Secrets come from gitignored local files (db-local.bat, mail-local.bat).
cd /d "%~dp0"
if exist "%~dp0db-local.bat" call "%~dp0db-local.bat"
if exist "%~dp0mail-local.bat" call "%~dp0mail-local.bat"
set "SPRING_PROFILES_ACTIVE=dev"
REM Use 8090 to avoid conflicts with other local projects on 8080.
if "%SERVER_PORT%"=="" set "SERVER_PORT=8090"
set "APP_CORS_ALLOWED_ORIGINS=http://localhost:5173,http://127.0.0.1:5173,http://192.168.100.186:5173"
C:\Users\AMR\Documents\maven\apache-maven-3.9.6\bin\mvn.cmd spring-boot:run
