# Foodie Seller Portal (Standalone — Pure Spring Boot + React)

- **Backend**: Spring Boot (`backend/`, Port `8082`, MySQL DB `foodie_db`)
- **Frontend**: React + Vite + Tailwind (`frontend/`, Port `5173`)

## Run in VS Code PowerShell
1. Verify your MySQL password in `backend\src\main\resources\application.properties`.
2. Run:
   ```powershell
   Set-ExecutionPolicy -Scope Process -ExecutionPolicy Bypass
   .\start-seller.ps1
   ```
3. Open `http://localhost:5173`.
