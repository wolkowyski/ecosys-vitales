import react from '@vitejs/plugin-react'
import { defineConfig } from 'vite'

// In development the API runs on :8080; in production Spring Boot serves this build.
export default defineConfig({
  plugins: [react()],
  server: { proxy: { '/api': 'http://localhost:8080' } },
  // Mantine core is one big chunk on purpose; pages and charts are split with lazy().
  build: { chunkSizeWarningLimit: 700 },
})
