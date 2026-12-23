import { defineConfig } from 'vite';
import react from '@vitejs/plugin-react';

// The website runs on port 5173. Requests to /api are passed on to the Spring Boot backend.
const backend = process.env.SMARTCOLD_API || 'http://127.0.0.1:8081';
const proxy = { '/api': { target: backend, changeOrigin: true } };

export default defineConfig({
  plugins: [react()],
  server: { port: 5173, strictPort: true, proxy },
  preview: { port: 5173, strictPort: true, proxy },
});
