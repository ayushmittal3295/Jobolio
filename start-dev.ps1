# Jobolio Windows Development Launcher
# Usage: Set your MySQL credentials in .env or environment variables, then run:
#   .\start-dev.ps1

$ErrorActionPreference = "Stop"

if (Test-Path ".env") {
    Get-Content ".env" | ForEach-Object {
        if ($_ -match "^\s*([^#][^=]+)=(.*)$") {
            $name = $matches[1].Trim()
            $val = $matches[2].Trim()
            [Environment]::SetEnvironmentVariable($name, $val, "Process")
        }
    }
    Write-Host "Loaded environment variables from .env" -ForegroundColor Cyan
}

Write-Host "Starting Jobolio Backend (Spring Boot on :8080)..." -ForegroundColor Green
Start-Process powershell -ArgumentList "-NoExit", "-Command", "Set-Location '$PSScriptRoot\backend'; mvn spring-boot:run"

Write-Host "Starting Jobolio Frontend (Vite on :5173)..." -ForegroundColor Green
Start-Process powershell -ArgumentList "-NoExit", "-Command", "Set-Location '$PSScriptRoot\frontend'; npm run dev"

Write-Host ""
Write-Host "Jobolio is starting:" -ForegroundColor Yellow
Write-Host "  Frontend: http://localhost:5173"
Write-Host "  Backend:  http://localhost:8080"
Write-Host "  Swagger:  http://localhost:8080/swagger-ui.html"
