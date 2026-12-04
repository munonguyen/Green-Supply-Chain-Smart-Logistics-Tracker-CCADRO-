import { afterEach, expect, it, vi } from 'vitest';

afterEach(() => {
  vi.unstubAllEnvs();
  vi.resetModules();
});

it('uses the site opened on the device for API and chat requests by default', async () => {
  vi.stubEnv('VITE_API_URL', '');
  const { gatewayUrl, chatSocketUrl, chatSocketPath } = await import('../services/api');
  expect(gatewayUrl('/api/v1/auth/token')).toBe(window.location.origin + '/api/v1/auth/token');
  expect(chatSocketUrl()).toBe(window.location.origin);
  expect(chatSocketPath()).toBe('/api/v1/chat/socket.io/');
});

it('preserves a configured gateway path in HTTP and Socket.IO endpoints', async () => {
  vi.stubEnv('VITE_API_URL', 'https://gateway.example.org/freight/');
  const { gatewayUrl, chatSocketUrl, chatSocketPath } = await import('../services/api');
  expect(gatewayUrl('/api/v1/assets')).toBe('https://gateway.example.org/freight/api/v1/assets');
  expect(chatSocketUrl()).toBe('https://gateway.example.org');
  expect(chatSocketPath()).toBe('/freight/api/v1/chat/socket.io/');
});
