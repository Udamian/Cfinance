import react from '@vitejs/plugin-react'
import { defineConfig } from 'vitest/config'
import { demoData } from './demo.plugin.ts'
import { mockApi } from './mock/plugin.ts'

// https://vite.dev/config/
export default defineConfig(({ mode }) => ({
  plugins: [react(), ...(mode === 'mock' ? [mockApi()] : []), ...(mode === 'demo' ? [demoData()] : [])],
  // La demo cuelga de la ruta que sea (GitHub Pages): rutas relativas, y en su propia carpeta.
  ...(mode === 'demo' ? { base: './', build: { outDir: 'dist-demo' } } : {}),
  server: {
    // En desarrollo el front llama a /api y Vite lo reenvía al backend local, sin CORS.
    // Con `npm run dev:mock` lo atiende el servidor de pruebas (mock/) y no hace falta backend.
    proxy:
      mode === 'mock'
        ? undefined
        : { '/api': { target: 'http://127.0.0.1:8080', rewrite: (path) => path.replace(/^\/api/, '') } },
  },
  test: {
    environment: 'jsdom',
    setupFiles: ['./src/test-setup.ts'],
    css: false,
  },
}))
