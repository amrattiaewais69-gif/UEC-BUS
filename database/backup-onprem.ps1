#Requires -Version 5.1
<#
.SYNOPSIS
  Nightly full backup of the on-prem UTMS MySQL database (docs/ONPREM.md).
.DESCRIPTION
  Runs mysqldump inside the `db` container (single-transaction, routines and
  events included) into .\backups and keeps the newest 30 archives.
  Schedule nightly via Task Scheduler:
    schtasks /create /tn "UTMS Nightly Backup" /tr "powershell -NoProfile -File 'C:\UTMS\database\backup-onprem.ps1'" /sc daily /st 03:00
.PARAMETER EnvFile
  Compose env file holding MYSQL_USER / MYSQL_DB (default: .\.env.prod
  next to the repo root).
#>
param(
    [string]$EnvFile = (Join-Path (Split-Path $PSScriptRoot -Parent) '.env.prod')
)

$ErrorActionPreference = 'Stop'

function Get-EnvValue([string]$Path, [string]$Key, [string]$Default = '') {
    $line = Select-String -Path $Path -Pattern "^\s*$Key\s*=\s*(.+?)\s*$" -ErrorAction SilentlyContinue |
        Select-Object -First 1
    if ($null -eq $line) { return $Default }
    return $line.Matches[0].Groups[1].Value
}

$Root = Split-Path $PSScriptRoot -Parent
$BackupDir = Join-Path $Root 'backups'
New-Item -ItemType Directory -Force -Path $BackupDir | Out-Null

$DbUser = Get-EnvValue $EnvFile 'MYSQL_USER' 'utms_app'
$DbPass = Get-EnvValue $EnvFile 'MYSQL_PASSWORD' ''
$DbName = Get-EnvValue $EnvFile 'MYSQL_DB' 'utms'
$Stamp = Get-Date -Format 'yyyyMMdd-HHmmss'
$FileName = "utms-full-$Stamp.sql"

Push-Location $Root
try {
    docker compose -f docker-compose.prod.yml exec -T -e "MYSQL_PWD=$DbPass" db mysqldump -u$DbUser --single-transaction --routines --events $DbName > (Join-Path $BackupDir $FileName)
}
finally {
    Pop-Location
}

# Retention: keep newest 30 (sql and legacy dump archives).
Get-ChildItem -Path $BackupDir -Filter 'utms-full-*.sql' |
    Sort-Object LastWriteTime -Descending |
    Select-Object -Skip 30 |
    Remove-Item -Force

Write-Output "wrote $BackupDir\$FileName"
