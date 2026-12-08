/// <reference types="vitest/config" />
import react from '@vitejs/plugin-react';
import { defineConfig } from 'vite';

// The server runs on :8080 (`make dev`). In development the SPA proxies the HTTP API and the
// WebSocket to it, so the browser sees a single origin, as in production (ADR 0015).
const SERVER = 'http://localhost:8080';

export default defineConfig({
  plugins: [react()],
  server: {
    port: 5173,
    strictPort: true,
    proxy: {
      '/api': SERVER,
      '/ws': { target: SERVER, ws: true },
    },
  },
  build: {
    sourcemap: true,
  },
  test: {
    // Unit and component tests only: e2e/ holds the Playwright scenarios (`pnpm e2e`).
    include: ['src/**/*.test.{ts,tsx}'],
    environment: 'jsdom',
    setupFiles: ['./src/test/setup.ts'],
    css: { modules: { classNameStrategy: 'non-scoped' } },
    restoreMocks: true,
  },
});
