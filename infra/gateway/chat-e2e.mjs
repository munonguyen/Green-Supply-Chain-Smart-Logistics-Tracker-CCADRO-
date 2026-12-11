#!/usr/bin/env node
import { readFileSync, writeFileSync } from 'node:fs';
import { createRequire } from 'node:module';
import { fileURLToPath } from 'node:url';
import { setTimeout as delay } from 'node:timers/promises';

const require = createRequire(new URL('../../frontend/package.json', import.meta.url));
const { io } = require('socket.io-client');
const config = JSON.parse(readFileSync('/tmp/verdant-real-stack/state.json', 'utf8'));
const base = 'http://127.0.0.1:18888';
const checks = [];
const sockets = [];
const sessions = {};
const assert = (condition, scenario) => {
  checks.push({ scenario, passed: Boolean(condition) });
  if (!condition) throw new Error(scenario);
};
async function api(path, actor, method = 'GET', body, expected = [200]) {
  const response = await fetch(base + '/api/v1' + path, {
    method, headers: { 'Content-Type': 'application/json', ...(actor ? { Authorization: 'Bearer ' + sessions[actor].token } : {}) },
    ...(body === undefined ? {} : { body: JSON.stringify(body) }),
    signal: AbortSignal.timeout(15000),
  });
  if (!expected.includes(response.status)) throw new Error('HTTP ' + response.status + ' on ' + path);
  const value = await response.json();
  return value.result;
}
async function ticket(actor) { return (await api('/chat/socket-ticket', actor, 'POST')).ticket; }
async function connect(value, transport, origin = 'http://localhost:5173', accepted = true) {
  const socket = io(base, { path: '/api/v1/chat/socket.io', transports: [transport],
    query: { ticket: value }, extraHeaders: { Origin: origin }, reconnection: false,
    autoConnect: false, timeout: 4000 });
  sockets.push(socket);
  let ready = false;
  socket.on('ready', () => { ready = true; });
  socket.on('connect_error', () => {});
  socket.connect();
  for (let i = 0; i < 50 && !ready; i++) await delay(100);
  assert(ready === accepted, transport + (accepted ? ' authenticates through Gateway' : ' rejects unauthorized ticket/origin'));
  if (!accepted) socket.disconnect();
  return socket;
}
const result = { passed: false, scope: 'Real IAM + MongoDB + single chat process behind Gateway; two transports, fresh-ticket reconnect and revocation. No multi-chat affinity/session-sharing claim.' };
try {
  for (const actor of ['alice', 'bob', 'driver']) {
    const response = await fetch(base + '/api/v1/auth/token', { method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ username: config.users[actor], password: config.password }) });
    if (response.status !== 200) throw new Error('Real IAM chat login failed: HTTP ' + response.status);
    sessions[actor] = (await response.json()).result;
  }
  const conversation = await api('/chat/conversations', 'alice', 'POST',
    { type: 'DM', title: 'Synthetic gateway chat', members: [config.users.bob] });
  const id = conversation.id;
  await api('/chat/conversations/' + id + '/messages', 'driver', 'GET', undefined, [403, 404]);
  assert(true, 'non-member cannot read conversation');
  const reusable = await ticket('bob');
  const polling = await connect(reusable, 'polling');
  await connect(reusable, 'websocket', 'http://localhost:5173', false);
  await connect(await ticket('alice'), 'websocket', 'https://untrusted.example.invalid', false);
  const websocket = await connect(await ticket('alice'), 'websocket');
  let delivered = false;
  polling.on('message', () => { delivered = true; });
  const body = { clientMessageId: 'gateway-' + Date.now(), messageType: 'TEXT', messageText: 'Vận chuyển thử nghiệm' };
  const message = await api('/chat/conversations/' + id + '/messages', 'alice', 'POST', body);
  const duplicate = await api('/chat/conversations/' + id + '/messages', 'alice', 'POST', body);
  assert(message.id === duplicate.id, 'duplicate message key is idempotent');
  for (let i = 0; i < 40 && !delivered; i++) await delay(100);
  assert(delivered, 'member receives actual Socket.IO fanout over polling');
  websocket.disconnect();
  await connect(await ticket('alice'), 'websocket');
  assert(true, 'reconnect obtains and consumes a fresh ticket');
  await api('/auth/logout', 'bob', 'POST', { token: sessions.bob.token, refreshToken: sessions.bob.refreshToken });
  for (let i = 0; i < 80 && polling.connected; i++) await delay(100);
  assert(!polling.connected, 'real IAM revocation disconnects already-open socket');
  await api('/chat/conversations', 'bob', 'GET', undefined, [401]);
  assert(true, 'revoked access token denied by Gateway');
  result.passed = true;
} finally {
  for (const socket of sockets) { socket.disconnect(); socket.io.disconnect(); }
  result.checks = checks;
  writeFileSync(fileURLToPath(new URL('../../docs/gateway/evidence/chat-e2e.json', import.meta.url)), JSON.stringify(result, null, 2) + '\n');
}
process.stdout.write(JSON.stringify(result) + '\n', () => process.exit(0));
