$Root = Split-Path -Parent $MyInvocation.MyCommand.Path
Write-Host "Starting Foodie Seller Portal (Pure Spring Boot + React)..." -ForegroundColor Green
Write-Host "  Frontend : http://localhost:5173" -ForegroundColor Cyan
Write-Host "  Backend  : http://localhost:8082 (MySQL DB: foodie_db)" -ForegroundColor Yellow
Start-Process powershell -ArgumentList "-NoExit", "-Command", "cd '$Root\backend'; mvn spring-boot:run"
Start-Process powershell -ArgumentList "-NoExit", "-Command", "cd '$Root\frontend'; npm install; npm run dev"
