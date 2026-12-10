import { afterEach, describe, expect, it, vi } from 'vitest';
import { AuthenticatedEventSource } from '../utils/AuthenticatedEventSource';
afterEach(() => { vi.unstubAllGlobals(); localStorage.clear(); });
describe('bearer SSE transport', () => {
  it('strips URL bearer, parses fragmented CRLF events and aborts on close', async () => {
    const encoder = new TextEncoder();
    const stream = new ReadableStream({ start(controller) {
      for (const text of ['id: 1\r', '\nevent: update\r\ndata: Xin ', 'chào\r\ndata: Việt Nam\r\n\r\n']) controller.enqueue(encoder.encode(text));
      // Keep connection open until explicit close.
    } });
    const fetcher = vi.fn().mockResolvedValue({ ok: true, headers: new Headers({ 'content-type': 'text/event-stream' }), body: stream });
    vi.stubGlobal('fetch', fetcher);
    const source = new AuthenticatedEventSource('/api/v1/tracking/stream?token=secret&customerId=A');
    const received = new Promise((resolve) => source.addEventListener('update', resolve));
    const event = await received;
    expect(event.data).toBe('Xin chào\nViệt Nam');
    expect(event.lastEventId).toBe('1');
    expect(fetcher.mock.calls[0][0]).not.toContain('secret');
    expect(fetcher.mock.calls[0][0]).toContain('customerId=A');
    expect(fetcher.mock.calls[0][1].headers.Authorization).toBe('Bearer secret');
    source.close();
    expect(fetcher.mock.calls[0][1].signal.aborted).toBe(true);
  });
  it('does not reconnect after authorization denial', async () => {
    localStorage.setItem('ccadro_token', 'secret');
    const fetcher = vi.fn().mockResolvedValue({ status: 403 });
    vi.stubGlobal('fetch', fetcher);
    const source = new AuthenticatedEventSource('/api/v1/notifications/stream');
    await new Promise((resolve) => setTimeout(resolve, 0));
    expect(source.readyState).toBe(2);
    expect(fetcher).toHaveBeenCalledTimes(1);
  });
});
