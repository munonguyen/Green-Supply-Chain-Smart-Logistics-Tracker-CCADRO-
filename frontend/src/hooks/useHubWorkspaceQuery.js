import { useCallback, useEffect, useRef } from 'react';
import { api } from '../services/api';

// Polls, commands and SSE share one in-flight read. A filter change cancels the old scope.
export function useHubWorkspaceQuery(params) {
  const key = JSON.stringify([params, window.localStorage.getItem('ccadro_token') || '']);
  const pending = useRef(null);
  const generation = useRef(0);
  useEffect(
    () => () => {
      generation.current += 1;
      pending.current?.controller.abort();
      pending.current = null;
    },
    [key]
  );
  return useCallback(
    (force = false) => {
      if (!force && pending.current?.key === key) return pending.current.promise;
      pending.current?.controller.abort();
      const controller = new AbortController();
      const current = ++generation.current;
      const promise = api
        .getHubShipperWorkspacePage(JSON.parse(key)[0], { signal: controller.signal })
        .then((result) => (generation.current === current ? result : null))
        .catch((error) => {
          if (controller.signal.aborted || generation.current !== current) return null;
          throw error;
        })
        .finally(() => {
          if (pending.current?.promise === promise) pending.current = null;
        });
      pending.current = { key, controller, promise };
      return promise;
    },
    [key]
  );
}
