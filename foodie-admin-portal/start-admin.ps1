$Root = Split-Path -Parent $MyInvocation.MyCommand.Path
Write-Host "Starting Foodie Admin Portal..." -ForegroundColor Green
Write-Host "  Frontend : http://localhost:5174 (Login: admin / Foodie@2026)" -ForegroundColor Cyan
Write-Host "  Backend  : http://localhost:8084 (MySQL DB: foodie_admin)" -ForegroundColor Yellow
Start-Process powershell -ArgumentList "-NoExit", "-Command", "cd '$Root\backend'; mvn spring-boot:run"
Start-Process powershell -ArgumentList "-NoExit", "-Command", "cd '$Root\frontend'; npm install; npm run dev"
