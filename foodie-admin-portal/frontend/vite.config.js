import { defineConfig } from "vite";
import react from "@vitejs/plugin-react";

// Admin Portal runs on its own dedicated port (5174) proxying /api to Admin Spring Boot (8084).
export default defineConfig({
  plugins: [react()],
  server: {
    port: 5174,
    strictPort: true,
    proxy: { "/api": "http://localhost:8084" },
  },
});
