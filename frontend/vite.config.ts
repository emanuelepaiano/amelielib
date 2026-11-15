import { defineConfig } from 'vitest/config'
import react from '@vitejs/plugin-react'

// Vite + React: la SPA gira su :5173 in dev e proxya /api sul backend Spring Boot (:8080).
export default defineConfig({
  plugins: [react()],
  server: {
    port: 5173,
    proxy: {
      '/api': { target: 'http://localhost:8080', changeOrigin: true },
      '/actuator': { target: 'http://localhost:8080', changeOrigin: true }
    }
  },
  test: {
    environment: 'jsdom',
    setupFiles: ['./src/test/setup.ts'],
    css: false
  }
})
