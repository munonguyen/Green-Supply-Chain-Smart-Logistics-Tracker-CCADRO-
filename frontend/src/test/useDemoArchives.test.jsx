import { act, renderHook } from '@testing-library/react';
import { beforeEach, expect, it } from 'vitest';
import useDemoArchives from '../systems/customer/features/portal/hooks/useDemoArchives';

beforeEach(() => localStorage.clear());

it('ignores persisted demo archive flags and blocks local writes for live sessions', () => {
  const stored = JSON.stringify({ contracts: ['HD-LIVE'], payments: ['PAY-LIVE'] });
  localStorage.setItem('ccadro_soft_deleted_cp_v1', stored);
  const { result } = renderHook(() => useDemoArchives(false));
  act(() => result.current.setArchived('contracts', 'HD-OTHER', true));
  expect(result.current.archives).toEqual({ contracts: [], payments: [] });
  expect(localStorage.getItem('ccadro_soft_deleted_cp_v1')).toBe(stored);
});

it('does not carry demo archive state into a live session', () => {
  const { result, rerender } = renderHook(({ demo }) => useDemoArchives(demo), {
    initialProps: { demo: true }
  });
  act(() => result.current.setArchived('contracts', 'HD-DEMO', true));
  expect(result.current.archives.contracts).toEqual(['HD-DEMO']);
  rerender({ demo: false });
  expect(result.current.archives.contracts).toEqual([]);
  act(() => result.current.setArchived('contracts', 'HD-LIVE', true));
  expect(JSON.parse(localStorage.getItem('ccadro_soft_deleted_cp_v1')).contracts).toEqual([
    'HD-DEMO'
  ]);
});
