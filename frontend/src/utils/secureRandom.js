const ALNUM = 'ABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789';
const UPPER = 'ABCDEFGHJKLMNPQRSTUVWXYZ';
const LOWER = 'abcdefghijkmnopqrstuvwxyz';
const DIGITS = '23456789';
const SYMBOLS = '@#$!%*?';

function getRandomUint32() {
  const buf = new Uint32Array(1);
  globalThis.crypto.getRandomValues(buf);
  return buf[0];
}

export function secureRandomFloat() {
  return getRandomUint32() / 0x100000000;
}

export function secureRandomInt(min, maxExclusive) {
  const span = maxExclusive - min;
  if (span <= 0) return min;
  return min + (getRandomUint32() % span);
}

export function secureRandomHex(length) {
  const byteCount = Math.ceil(length / 2);
  const bytes = new Uint8Array(byteCount);
  globalThis.crypto.getRandomValues(bytes);
  return Array.from(bytes, (b) => b.toString(16).padStart(2, '0'))
    .join('')
    .slice(0, length);
}

export function secureRandomAlnum(length) {
  const bytes = new Uint8Array(length);
  globalThis.crypto.getRandomValues(bytes);
  return Array.from(bytes, (b) => ALNUM[b % ALNUM.length]).join('');
}

export function generateTemporaryPassword(length = 12) {
  const required = [
    UPPER[secureRandomInt(0, UPPER.length)],
    LOWER[secureRandomInt(0, LOWER.length)],
    DIGITS[secureRandomInt(0, DIGITS.length)],
    SYMBOLS[secureRandomInt(0, SYMBOLS.length)],
  ];
  const pool = UPPER + LOWER + DIGITS + SYMBOLS;
  const chars = [...required];
  while (chars.length < length) {
    chars.push(pool[secureRandomInt(0, pool.length)]);
  }
  for (let i = chars.length - 1; i > 0; i -= 1) {
    const j = secureRandomInt(0, i + 1);
    [chars[i], chars[j]] = [chars[j], chars[i]];
  }
  return chars.join('');
}
