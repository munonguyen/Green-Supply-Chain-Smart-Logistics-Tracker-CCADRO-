import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';

describe('private document downloads', () => {
  beforeEach(() => { vi.resetModules(); window.localStorage.setItem('ccadro_token', 'server-jwt'); });
  afterEach(() => { vi.unstubAllGlobals(); window.localStorage.clear(); });
  it('requests an expiring ticket then sends the JWT again for the document bytes', async () => {
    const fetch = vi.fn().mockResolvedValueOnce({ ok: true, status: 200, text: async () => JSON.stringify({ code: 1000, result: { ticket: 'actor-bound-ticket' } }) })
      .mockResolvedValueOnce({ ok: true, status: 200, arrayBuffer: async () => new TextEncoder().encode('%PDF-example').buffer });
    vi.stubGlobal('fetch', fetch);
    const { api } = await import('../services/api');
    const response = await api.getIssuedContract('C-1');
    expect(window.atob(response.result)).toBe('%PDF-example');
    expect(fetch.mock.calls[0][0]).toContain('/verification/private-link?kind=ISSUED');
    expect(fetch.mock.calls[1][0]).toContain('/private-document?kind=ISSUED&ticket=actor-bound-ticket');
    expect(fetch.mock.calls[1][1]).toMatchObject({ cache: 'no-store', headers: { Authorization: 'Bearer server-jwt' } });
  });
  it('surfaces access denial and never falls back to the old document endpoint', async () => {
    const fetch = vi.fn().mockResolvedValueOnce({ ok: true, status: 200, text: async () => JSON.stringify({ result: { ticket: 'ticket' } }) })
      .mockResolvedValueOnce({ ok: false, status: 403, json: async () => ({ message: 'Access denied' }) });
    vi.stubGlobal('fetch', fetch);
    const { api } = await import('../services/api');
    await expect(api.getIssuedContract('C-1')).rejects.toMatchObject({ status: 403 });
    expect(fetch).toHaveBeenCalledTimes(2);
  });
});
