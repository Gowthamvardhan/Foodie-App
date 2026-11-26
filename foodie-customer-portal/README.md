# Foodie Customer Portal (Standalone)

- **Backend**: Spring Boot (`backend/`, Port `8081`, MySQL DB `foodie_customer`)
- **Frontend**: React + Vite (`frontend/`, Port `5173`)

## Run in VS Code PowerShell
1. Verify your MySQL password in `backend\src\main\resources\application.properties`.
2. Run:
   ```powershell
   Set-ExecutionPolicy -Scope Process -ExecutionPolicy Bypass
   .\start-customer.ps1
   ```
3. Open `http://localhost:5173`.
