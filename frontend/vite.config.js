import { defineConfig } from 'vite'
import react from '@vitejs/plugin-react'

// https://vite.dev/config/
export default defineConfig({
  plugins: [react()],
  server: {
    host: "0.0.0.0", // required for Docker
    port: 5173,
    // Dev only: send API calls to the Spring Boot backend (nginx does this in Docker)
    proxy: {
      "/api": process.env.API_URL || "http://localhost:5001",
    },
  },
})
