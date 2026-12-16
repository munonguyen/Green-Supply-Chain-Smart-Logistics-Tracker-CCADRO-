// Client hints for race fencing only. The server still verifies every JWT.
function claims(token) {
  try {
    const part = token.split('.')[1].replace(/-/g, '+').replace(/_/g, '/');
    return JSON.parse(window.atob(part.padEnd(Math.ceil(part.length / 4) * 4, '=')));
  } catch { return {}; }
}
export const sessionId = token => claims(token).sid;
export const tokenSubject = token => claims(token).sub;
export const sameSession = (first, second) => Boolean(first && second &&
  (first === second || (sessionId(first) && sessionId(first) === sessionId(second))));
