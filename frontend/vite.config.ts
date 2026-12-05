import { defineConfig } from 'vite'
import react from '@vitejs/plugin-react'
export default defineConfig({
  plugins: [react()],
  server: {
    port: 3000,
    strictPort: true,
    proxy: {
      '/v1': 'http://localhost:8080',
      '/v2': 'http://localhost:8080',
    },
  },
})
