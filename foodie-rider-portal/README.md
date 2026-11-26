# Foodie Rider Portal (Standalone)

- **Backend**: Spring Boot (`backend/`, Port `8083`, MySQL DB `foodie_admin`)
- **Frontend**: React + Vite (`frontend/`, Port `5173`)

## Run in VS Code PowerShell
1. Verify your MySQL password in `backend\src\main\resources\application.properties`.
2. Run:
   ```powershell
   Set-ExecutionPolicy -Scope Process -ExecutionPolicy Bypass
   .\start-rider.ps1
   ```
3. Open `http://localhost:5173`.
