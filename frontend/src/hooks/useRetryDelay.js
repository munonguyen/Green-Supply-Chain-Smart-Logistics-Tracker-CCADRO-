import { useEffect, useState } from 'react';

// A countdown only. It never resubmits a write when the timer ends.
export function useRetryDelay(retryAt) {
  const [now, setNow] = useState(Date.now);
  useEffect(() => {
    setNow(Date.now());
    if (!retryAt || retryAt <= Date.now()) return undefined;
    const timer = setInterval(() => {
      const current = Date.now();
      setNow(current);
      if (current >= retryAt) clearInterval(timer);
    }, 250);
    return () => clearInterval(timer);
  }, [retryAt]);
  return Math.max(0, Math.ceil(((retryAt || 0) - now) / 1000));
}
