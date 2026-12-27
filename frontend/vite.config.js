import { defineConfig } from 'vite'
import react from '@vitejs/plugin-react'

// https://vite.dev/config/
export default defineConfig({
  plugins: [react()],
  // La API se pide siempre al mismo dominio de la web. En producción lo resuelve vercel.json.
  server: { proxy: { '/api': 'http://localhost:8080' } },
})
