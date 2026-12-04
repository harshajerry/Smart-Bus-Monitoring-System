import { defineConfig } from "vite";
import react from "@vitejs/plugin-react";

// In development the browser talks to port 5173 and Vite forwards /api and the WebSocket (/ws) to the Spring Boot backend on port 8000.
export default defineConfig({
  plugins: [react()],
  server: {
    port: 5173,
    host: true, // so a phone on the same Wi-Fi can open the passenger page
    proxy: {
      "/api": "http://localhost:8000",
      "/health": "http://localhost:8000",
      "/ws": { target: "http://localhost:8000", ws: true },
    },
  },
});
