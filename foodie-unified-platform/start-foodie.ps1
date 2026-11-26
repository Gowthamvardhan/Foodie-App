# Foodie Unified Multi-Portal Launcher (Pure Spring Boot + React, Windows PowerShell)
# Run from the project root folder:  .\start-foodie.ps1

$Root = Split-Path -Parent $MyInvocation.MyCommand.Path

Write-Host "Starting Foodie Unified Platform (Pure Spring Boot + React)..." -ForegroundColor Yellow
Write-Host "  Unified Portal (Login + Customer + Seller + Rider) : http://localhost:5173" -ForegroundColor Green
Write-Host "  Admin Portal (Separate Port)                       : http://localhost:5174" -ForegroundColor Cyan

# Pure Spring Boot Backends (No Node.js backend)
Start-Process powershell -ArgumentList "-NoExit", "-Command", "cd '$Root\backend\customer-service'; mvn spring-boot:run"
Start-Process powershell -ArgumentList "-NoExit", "-Command", "cd '$Root\backend\seller-service'; mvn spring-boot:run"
Start-Process powershell -ArgumentList "-NoExit", "-Command", "cd '$Root\backend\rider-service'; mvn spring-boot:run"
Start-Process powershell -ArgumentList "-NoExit", "-Command", "cd '$Root\backend\admin-service'; mvn spring-boot:run"

# React / Vite Frontends (2 ports total: 5173 for Login/Customer/Seller/Rider, 5174 for Admin)
Start-Process powershell -ArgumentList "-NoExit", "-Command", "cd '$Root\frontend\unified-portal'; npm install; npm run dev"
Start-Process powershell -ArgumentList "-NoExit", "-Command", "cd '$Root\frontend\admin-portal'; npm install; npm run dev"
