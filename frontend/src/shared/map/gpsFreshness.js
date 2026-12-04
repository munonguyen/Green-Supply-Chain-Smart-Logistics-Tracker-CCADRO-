// A new fix is expected within two 15-second driver polling intervals.
export const MAX_FIX_AGE_MS = 30_000;

export function gpsAgeMs(observedAt, now) {
  if (!observedAt) return null;
  const age = now - Date.parse(observedAt);
  return Number.isFinite(age) && age >= -5000 ? Math.max(0, age) : null;
}
