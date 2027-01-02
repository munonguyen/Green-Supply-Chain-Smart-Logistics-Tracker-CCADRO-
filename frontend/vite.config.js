import { defineConfig } from 'vite';
import react from '@vitejs/plugin-react';
import path from 'path';
import { BRAND_ICON, BRAND_NAME } from './src/config/brand.js';
import { fileURLToPath } from 'url';

const gatewayTarget = process.env.API_GATEWAY_URL || 'http://127.0.0.1:8888';
const __dirname = path.dirname(fileURLToPath(import.meta.url));

export default defineConfig({
  plugins: [react()],
  define: {
    'import.meta.env.VITE_BRAND_NAME': JSON.stringify(BRAND_NAME),
    'import.meta.env.VITE_BRAND_ICON': JSON.stringify(BRAND_ICON)
  },
  resolve: {
    alias: {
      '@': path.resolve(__dirname, './src')
    }
  },
  server: {
    port: 5173,
    host: true,
    proxy: {
      '/api': {
        target: gatewayTarget,
        ws: true
      },
      '/actuator': {
        target: gatewayTarget
      }
    }
  },
  test: {
    globals: true,
    environment: 'jsdom',
    maxWorkers: 2,
    minWorkers: 1,
    testTimeout: 30000,
    setupFiles: './src/test/setup.js',
    coverage: {
      provider: 'v8',
      reporter: ['text', 'lcov'],
      reportsDirectory: './coverage'
    }
  }
});
