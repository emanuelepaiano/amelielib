import { defineConfig } from 'vitest/config'
import react from '@vitejs/plugin-react'

// Vite + React: la SPA gira su :5173 in dev e proxya /api sul backend Spring Boot (:8080).
export default defineConfig({
  plugins: [react()],
  server: {
    port: 5173,
    proxy: {
      // target esplicito IPv4: su macOS "localhost" può risuolvere su ::1,
      // dove il binding Docker di :8080 non è sempre raggiungibile
      '/api': { target: 'http://127.0.0.1:8080', changeOrigin: true },
      '/actuator': { target: 'http://127.0.0.1:8080', changeOrigin: true }
    }
  },
  test: {
    environment: 'jsdom',
    // globals necessari per l'auto-cleanup di Testing Library tra i test
    globals: true,
    setupFiles: ['./src/test/setup.ts'],
    css: false
  }
})
