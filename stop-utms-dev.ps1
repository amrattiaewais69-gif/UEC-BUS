# Stop UTMS (local dev) started by start-utms-dev.
# Kills the project's backend (java in backend\target) and frontend (node vite in frontend).

$ErrorActionPreference = 'SilentlyContinue'
$root = Split-Path -Parent $MyInvocation.MyCommand.Path
$backendPath = Join-Path $root 'backend'
$frontendPath = Join-Path $root 'frontend'

$stopped = @()

# Backend: java process whose command line references this project's backend folder/target
Get-CimInstance Win32_Process -Filter "Name='java.exe'" | ForEach-Object {
  $cmd = $_.CommandLine
  if ($cmd -and ($cmd -like "*$backendPath*" -or $cmd -like '*utms*backend*' -or $cmd -like '*edu.uec.utms*')) {
    Stop-Process -Id $_.ProcessId -Force -ErrorAction SilentlyContinue
    $stopped += "java.exe (PID $($_.ProcessId))"
  }
}

# Frontend: node process running vite/dev from this project's frontend folder
Get-CimInstance Win32_Process -Filter "Name='node.exe'" | ForEach-Object {
  $cmd = $_.CommandLine
  if ($cmd -and ($cmd -like "*$frontendPath*" -or ($cmd -like '*vite*' -and $cmd -like '*utms*'))) {
    Stop-Process -Id $_.ProcessId -Force -ErrorAction SilentlyContinue
    $stopped += "node.exe (PID $($_.ProcessId))"
  }
}

if ($stopped.Count -eq 0) {
  Write-Output 'UTMS dev processes: none found.'
} else {
  Write-Output 'Stopped:'
  $stopped | ForEach-Object { Write-Output " - $_" }
}
