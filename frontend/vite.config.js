import { defineConfig } from 'vite';
import react from '@vitejs/plugin-react';
import path from 'path';
import { BRAND_ICON, BRAND_NAME } from './src/config/brand.js';
import { fileURLToPath } from 'url';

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
        target: 'http://localhost:8888',
        changeOrigin: true
      },
      '/actuator': {
        target: 'http://localhost:8888',
        changeOrigin: true
      }
    }
  },
  test: {
    globals: true,
    environment: 'jsdom',
    setupFiles: './src/test/setup.js'
  }
});
