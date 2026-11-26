# Foodie Unified Multi-Portal Platform (Pure Spring Boot + React)

Complete project with top-level `frontend/` and `backend/` folders — **100% Spring Boot + MySQL backends** (Seller has been migrated completely to pure Spring Boot with zero Node.js gateway) and **React (Vite) frontends**:

- **Single Port (`http://localhost:5173`)**: Unified Foodie Login Page (`/`) for **Customer**, **Seller**, and **Rider** — logging in redirects directly to `/customer/`, `/seller/dashboard`, or `/rider/` on the same port with full CSS isolation and zero extra changes to any portal's original features, animations, or design.
- **Separate Admin Port (`http://localhost:5174`)**: Dedicated Foodie Admin Portal (`frontend/admin-portal`).
- **Real-Time Cross-Portal Sync**: Customer registrations & orders, Seller status & store updates, and Rider accept/pickup/delivery updates automatically reflect across all other portals.

## Project Structure

```text
foodie-unified-platform/
├── frontend/
│   ├── unified-portal/     # Port 5173: Login (/), Customer (/customer/), Seller (/seller/), Rider (/rider/)
│   └── admin-portal/       # Port 5174: Admin Portal
├── backend/
│   ├── customer-service/   # Spring Boot (Port 8081, DB: foodie_customer)
│   ├── seller-service/     # Pure Spring Boot (Port 8082, DB: foodie_db — auth, uploads & API)
│   ├── rider-service/      # Spring Boot (Port 8083, DB: foodie_admin)
│   └── admin-service/      # Spring Boot (Port 8084, DB: foodie_admin)
└── start-foodie.ps1        # One-command Windows PowerShell launcher
```

## Run in VS Code (Windows PowerShell)

1. Confirm your local MySQL password in each backend's `src/main/resources/application.properties`.
2. From the project root, run:
   ```powershell
   Set-ExecutionPolicy -Scope Process -ExecutionPolicy Bypass
   .\start-foodie.ps1
   ```
3. Open `http://localhost:5173` for **Customer, Seller, and Rider** login/portals, and `http://localhost:5174` for **Admin**.
