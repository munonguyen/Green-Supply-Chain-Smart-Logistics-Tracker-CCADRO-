import { act, renderHook, waitFor } from '@testing-library/react';
import { it, expect, vi, afterEach } from 'vitest';
import { useHubWorkspaceQuery } from '../hooks/useHubWorkspaceQuery';
import { api } from '../services/api';
afterEach(() => vi.restoreAllMocks());
it('coalesces concurrent poll and SSE reads but invalidates an in-flight read after a write', async () => {
  const pending = [];
  vi.spyOn(api, 'getHubShipperWorkspacePage').mockImplementation(
    () => new Promise((resolve) => pending.push(resolve))
  );
  const { result } = renderHook(() => useHubWorkspaceQuery({ hubCode: 'A' }));
  let first, again, fresh;
  act(() => {
    first = result.current();
    again = result.current();
  });
  expect(first).toBe(again);
  expect(api.getHubShipperWorkspacePage).toHaveBeenCalledTimes(1);
  const signal = api.getHubShipperWorkspacePage.mock.calls[0][1].signal;
  act(() => {
    fresh = result.current(true);
  });
  expect(signal.aborted).toBe(true);
  pending[0]({ data: 'old' });
  pending[1]({ data: 'new' });
  await expect(first).resolves.toBeNull();
  await expect(fresh).resolves.toEqual({ data: 'new' });
});
it('ignores a late response after changing hub scope', async () => {
  let finishOld;
  vi.spyOn(api, 'getHubShipperWorkspacePage').mockImplementation((params) =>
    params.hubCode === 'A'
      ? new Promise((resolve) => {
          finishOld = resolve;
        })
      : Promise.resolve({ data: 'B' })
  );
  const { result, rerender } = renderHook(({ hubCode }) => useHubWorkspaceQuery({ hubCode }), {
    initialProps: { hubCode: 'A' }
  });
  let old;
  act(() => {
    old = result.current();
  });
  await waitFor(() => expect(finishOld).toBeTypeOf('function'));
  rerender({ hubCode: 'B' });
  await expect(result.current()).resolves.toEqual({ data: 'B' });
  finishOld({ data: 'A' });
  await expect(old).resolves.toBeNull();
});
