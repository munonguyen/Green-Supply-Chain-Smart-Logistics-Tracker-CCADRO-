/** SSE over fetch: bearer stays in Authorization, never in request URL or access logs. */
export class AuthenticatedEventSource {
  constructor(input) {
    const url = new URL(input, window.location.href);
    this.initialToken = url.searchParams.get('token');
    url.searchParams.delete('token');
    this.url = url.href;
    this.readyState = 0;
    this.listeners = new Map();
    this.lastEventId = '';
    this.retryMs = 1000;
    this.closed = false;
    this.connect();
  }
  addEventListener(name, listener) {
    const listeners = this.listeners.get(name) || new Set();
    listeners.add(listener);
    this.listeners.set(name, listeners);
  }
  removeEventListener(name, listener) { this.listeners.get(name)?.delete(listener); }
  emit(name, data = '') {
    const event = new MessageEvent(name, { data, lastEventId: this.lastEventId });
    this.listeners.get(name)?.forEach((listener) => listener(event));
    this[`on${name}`]?.(event);
  }
  async connect() {
    if (this.closed) return;
    this.controller = new AbortController();
    let reader;
    try {
      const token = window.localStorage.getItem('ccadro_token') ||
        window.localStorage.getItem('ccadro_access_token_v1') ||
        window.sessionStorage.getItem('ccadro_access_token_v1') || this.initialToken;
      this.initialToken = null;
      if (!token) { this.close(); return; }
      const headers = { Accept: 'text/event-stream', Authorization: `Bearer ${token}` };
      if (this.lastEventId) headers['Last-Event-ID'] = this.lastEventId;
      const response = await fetch(this.url, { headers, signal: this.controller.signal, credentials: 'same-origin', cache: 'no-store' });
      if (response.status === 401 || response.status === 403) { this.emit('error'); this.close(); return; }
      if (!response.ok || !response.headers.get('content-type')?.includes('text/event-stream') || !response.body)
        throw new Error('Stream unavailable');
      this.readyState = 1;
      this.emit('open');
      reader = response.body.getReader();
      const decoder = new TextDecoder();
      let buffer = '', data = '', event = 'message';
      while (!this.closed) {
        const part = await reader.read();
        if (part.done) break;
        buffer += decoder.decode(part.value, { stream: true });
        if (buffer.length + data.length > 262144) throw new Error('SSE event too large');
        let match;
        while ((match = /\r\n|\n|\r(?!$)/.exec(buffer))) {
          const line = buffer.slice(0, match.index);
          buffer = buffer.slice(match.index + match[0].length);
          if (!line) {
            if (data) this.emit(event, data.slice(0, -1));
            event = 'message'; data = '';
          } else if (!line.startsWith(':')) {
            const colon = line.indexOf(':');
            const field = colon < 0 ? line : line.slice(0, colon);
            const value = colon < 0 ? '' : line.slice(colon + 1).replace(/^ /, '');
            if (field === 'data') data += `${value}\n`;
            if (field === 'event') event = value || 'message';
            if (field === 'id' && !value.includes('\0')) this.lastEventId = value;
            if (field === 'retry' && /^\d+$/.test(value)) this.retryMs = Math.max(1000, Math.min(10000, Number(value)));
          }
        }
      }
    } catch {
      // Avoid logging request headers or tokens, including errors supplied by fetch implementations.
    } finally {
      await reader?.cancel().catch(() => {});
      if (!this.closed) {
        this.readyState = 0;
        this.emit('error');
        this.timer = setTimeout(() => this.connect(), this.retryMs);
        this.retryMs = Math.min(10000, this.retryMs * 2);
      }
    }
  }
  close() {
    this.closed = true;
    this.readyState = 2;
    clearTimeout(this.timer);
    this.controller?.abort();
  }
}
