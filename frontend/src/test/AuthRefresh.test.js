import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { api } from '../services/api';

function jsonResponse(body, status = 200) {
  return {
    ok: status >= 200 && status < 300,
    status,
    json: async () => body,
    text: async () => JSON.stringify(body)
  };
}
const jwt = (sid, version) => 'eyJtest.' + btoa(JSON.stringify({ sid, version })) + '.signature';

describe('cookie-only session coordination', () => {
  let storageDescriptor, locksDescriptor;
  beforeEach(() => {
    storageDescriptor = Object.getOwnPropertyDescriptor(window, 'localStorage');
    locksDescriptor = Object.getOwnPropertyDescriptor(navigator, 'locks');
    const values = new Map();
    Object.defineProperty(window, 'localStorage', {
      configurable: true,
      value: {
        getItem: (key) => values.get(key) ?? null,
        setItem: (key, value) => values.set(key, String(value)),
        removeItem: (key) => values.delete(key),
        clear: () => values.clear()
      }
    });
    Object.defineProperty(navigator, 'locks', {
      configurable: true,
      value: { request: vi.fn((_name, task) => task()) }
    });
    localStorage.setItem('ccadro_token', 'old-access-token');
    localStorage.setItem('ccadro_refresh_token', 'legacy-secret');
  });
  afterEach(() => {
    vi.restoreAllMocks();
    vi.unstubAllGlobals();
    Object.defineProperty(window, 'localStorage', storageDescriptor);
    if (locksDescriptor) Object.defineProperty(navigator, 'locks', locksDescriptor);
    else delete navigator.locks;
  });

  it('shares one cookie rotation and never stores, sends or broadcasts a refresh secret', async () => {
    let resolveFetch;
    const fetchMock = vi.fn(
      () =>
        new Promise((resolve) => {
          resolveFetch = resolve;
        })
    );
    vi.stubGlobal('fetch', fetchMock);
    const event = vi.fn();
    window.addEventListener('ccadro-token-refreshed', event);
    const first = api.refreshToken();
    const second = api.refreshToken();
    expect(fetchMock).toHaveBeenCalledTimes(1);
    expect(fetchMock.mock.calls[0][1]).toMatchObject({ credentials: 'include', body: '{}' });
    resolveFetch(
      jsonResponse({ result: { token: 'new-access-token', refreshToken: 'old-server-secret' } })
    );
    const values = await Promise.all([first, second]);
    expect(values[0]).toEqual({ token: 'new-access-token' });
    expect(localStorage.getItem('ccadro_refresh_token')).toBeNull();
    expect(JSON.stringify(event.mock.calls[0][0].detail)).not.toContain('secret');
    window.removeEventListener('ccadro-token-refreshed', event);
  });

  it('keeps the access session on a temporary refresh outage and discards legacy secret storage', async () => {
    vi.stubGlobal(
      'fetch',
      vi
        .fn()
        .mockResolvedValueOnce(jsonResponse({}, 401))
        .mockResolvedValueOnce(jsonResponse({}, 503))
    );
    await expect(api.getUsers()).rejects.toMatchObject({ status: 401 });
    expect(localStorage.getItem('ccadro_token')).toBe('old-access-token');
    expect(localStorage.getItem('ccadro_refresh_token')).toBeNull();
  });

  it('serializes two module/tab callers using only the shared access marker', async () => {
    localStorage.setItem('ccadro_token', jwt('tab-session', 1));
    let tail = Promise.resolve();
    navigator.locks.request = (_name, task) => {
      const p = tail.then(task);
      tail = p.catch(() => {});
      return p;
    };
    vi.resetModules();
    const other = (await import('../services/api')).api;
    const fetchMock = vi
      .fn()
      .mockResolvedValue(jsonResponse({ result: { token: jwt('tab-session', 2) } }));
    vi.stubGlobal('fetch', fetchMock);
    const results = await Promise.all([api.refreshToken(), other.refreshToken()]);
    expect(fetchMock).toHaveBeenCalledTimes(1);
    expect(results.map((r) => r.token)).toEqual([jwt('tab-session', 2), jwt('tab-session', 2)]);
  });

  it('never retries an old request under an account signed in by another tab', async () => {
    localStorage.setItem('ccadro_token', jwt('account-a', 1));
    const fetchMock = vi.fn().mockImplementation(async () => {
      localStorage.setItem('ccadro_token', jwt('account-b', 1));
      return jsonResponse({}, 401);
    });
    vi.stubGlobal('fetch', fetchMock);
    await expect(api.getUsers()).rejects.toMatchObject({ status: 409, code: 'SESSION_CHANGED' });
    expect(fetchMock).toHaveBeenCalledTimes(1);
    expect(localStorage.getItem('ccadro_token')).toBe(jwt('account-b', 1));
  });

  it('reuses an already rotated access token after an old request returns 401', async () => {
    localStorage.setItem('ccadro_token', jwt('same-account', 1));
    const fetchMock = vi.fn().mockImplementationOnce(async () => {
      localStorage.setItem('ccadro_token', jwt('same-account', 2));
      return jsonResponse({}, 401);
    }).mockResolvedValueOnce(jsonResponse({ result: [] }));
    vi.stubGlobal('fetch', fetchMock);
    await expect(api.getUsers()).resolves.toEqual({ result: [] });
    expect(fetchMock).toHaveBeenCalledTimes(2);
    expect(fetchMock.mock.calls.every(([url]) => !url.includes('/auth/refresh'))).toBe(true);
    expect(fetchMock.mock.calls[1][1].headers.Authorization).toBe('Bearer '+jwt('same-account', 2));
  });

  it('requires re-login instead of racing cookie rotation when Web Locks are unavailable', async () => {
    Object.defineProperty(navigator, 'locks', { configurable: true, value: undefined });
    const fetchMock = vi.fn();
    vi.stubGlobal('fetch', fetchMock);
    await expect(api.refreshToken()).rejects.toMatchObject({
      status: 401,
      code: 'BROWSER_LOCKS_REQUIRED'
    });
    expect(fetchMock).not.toHaveBeenCalled();
  });

  it('never refreshes a cleared session after waiting for another tab logout', async () => {
    navigator.locks.request = async (_name, task) => {
      localStorage.removeItem('ccadro_token');
      return task();
    };
    const fetchMock = vi.fn();
    vi.stubGlobal('fetch', fetchMock);
    await expect(api.refreshToken()).rejects.toMatchObject({ status: 401 });
    expect(fetchMock).not.toHaveBeenCalled();
  });

  it('does not revoke a new account/session from a stale logout callback', async () => {
    localStorage.setItem('ccadro_token', jwt('new-session', 1));
    const fetchMock = vi.fn();
    vi.stubGlobal('fetch', fetchMock);
    await expect(api.logout(jwt('old-session', 1))).rejects.toMatchObject({ status: 409 });
    expect(fetchMock).not.toHaveBeenCalled();
  });

  it('logs out the current rotation of the same session and clears state only on success', async () => {
    const current = jwt('same-session', 2);
    localStorage.setItem('ccadro_token', current);
    const fetchMock = vi.fn().mockResolvedValue(jsonResponse({ code: 1000 }));
    vi.stubGlobal('fetch', fetchMock);
    await api.logout(jwt('same-session', 1));
    expect(fetchMock.mock.calls[0][1]).toMatchObject({
      credentials: 'include',
      body: '{}',
      headers: { Authorization: 'Bearer ' + current }
    });
    expect(localStorage.getItem('ccadro_token')).toBeNull();
  });

  it('preserves the current session when server logout cannot be confirmed', async () => {
    vi.stubGlobal(
      'fetch',
      vi.fn().mockResolvedValue(jsonResponse({ message: 'Unavailable' }, 503))
    );
    await expect(api.logout('old-access-token')).rejects.toMatchObject({ status: 503 });
    expect(localStorage.getItem('ccadro_token')).toBe('old-access-token');
  });
});
