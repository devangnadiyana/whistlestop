import process from "node:process";
import { defineConfig } from "vite";
import react from "@vitejs/plugin-react";

// The dashboard calls the API with relative paths such as /api/staff/orders, and the dev
// server forwards them to Spring Boot. In Docker Compose the API is the "app" service;
// run on its own it is on localhost:8080.
const apiTarget = process.env.API_PROXY_TARGET || "http://localhost:8080";

export default defineConfig({
    plugins: [react()],
    server: {
        proxy: {
            "/api": {
                target: apiTarget,
                changeOrigin: true,
            },
        },
    },
});
