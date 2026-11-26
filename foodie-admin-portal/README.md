# Foodie Admin Portal (Standalone)

- **Backend**: Spring Boot (`backend/`, Port `8084`, MySQL DB `foodie_admin`)
- **Frontend**: React + Vite (`frontend/`, Port `5174`)

## Run in VS Code PowerShell
1. Verify your MySQL password in `backend\src\main\resources\application.properties`.
2. Run:
   ```powershell
   Set-ExecutionPolicy -Scope Process -ExecutionPolicy Bypass
   .\start-admin.ps1
   ```
3. Open `http://localhost:5174` (default login: `admin` / `Foodie@2026`).
