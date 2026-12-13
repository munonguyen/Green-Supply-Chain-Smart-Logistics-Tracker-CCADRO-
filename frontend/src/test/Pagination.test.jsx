import React from 'react';
import { act, renderHook, waitFor, render, screen, fireEvent } from '@testing-library/react';
import { beforeEach, afterEach, it, expect, vi } from 'vitest';
import { api } from '../services/api';
import { useRemoteList, useListSummary } from '../hooks/usePagedList';
import PagedSelect from '../shared/components/pagination/PagedSelect';
import Pagination from '../shared/components/pagination/Pagination';
const response = (page = 0, total = 42, content = [{ id: 'row-' + page }]) => ({
  result: content,
  pagination: {
    page,
    size: 20,
    totalElements: total,
    totalPages: Math.ceil(total / 20),
    hasNext: (page + 1) * 20 < total
  }
});
beforeEach(() => {
  vi.spyOn(api, 'getListPage').mockImplementation((_, p) => Promise.resolve(response(p.page)));
});
afterEach(() => vi.restoreAllMocks());
it('uses server totals, resets filters to page zero, and clamps after deleting the final page', async () => {
  const { result, rerender } = renderHook(({ status }) => useRemoteList('shipments', { status }), {
    initialProps: { status: 'DRAFT' }
  });
  await waitFor(() => expect(result.current.pagination?.totalElements).toBe(42));
  act(() => result.current.setPage(2));
  await waitFor(() => expect(result.current.items[0]?.id).toBe('row-2'));
  api.getListPage.mockImplementation((_, p) => Promise.resolve(response(p.page, 40)));
  act(() => result.current.reload());
  await waitFor(() => expect(result.current.page).toBe(1));
  await waitFor(() => expect(result.current.loading).toBe(false));
  rerender({ status: 'COMPLETED' });
  await waitFor(() => expect(result.current.page).toBe(0));
  await waitFor(() =>
    expect(api.getListPage).toHaveBeenLastCalledWith(
      'shipments',
      expect.objectContaining({ page: 0, status: 'COMPLETED' }),
      expect.any(Object)
    )
  );
});
it('aborts and ignores a late response from the previous filter', async () => {
  let resolveOld;
  api.getListPage.mockImplementation((_, p) =>
    p.status === 'OLD'
      ? new Promise((r) => {
          resolveOld = r;
        })
      : Promise.resolve(response(0, 1, [{ id: 'current' }]))
  );
  const { result, rerender } = renderHook(({ status }) => useRemoteList('shipments', { status }), {
    initialProps: { status: 'OLD' }
  });
  await waitFor(() => expect(resolveOld).toBeTypeOf('function'));
  const signal = api.getListPage.mock.calls[0][2].signal;
  rerender({ status: 'NEW' });
  await waitFor(() => expect(result.current.items[0]?.id).toBe('current'));
  expect(signal.aborted).toBe(true);
  await act(async () => resolveOld(response(0, 999, [{ id: 'stale' }])));
  expect(result.current.items).toEqual([{ id: 'current' }]);
});
it('shows errors without substituting cached demo records and provides retry', async () => {
  api.getListPage.mockRejectedValue(new Error('Database unavailable'));
  const { result } = renderHook(() => useRemoteList('payments'));
  await waitFor(() => expect(result.current.error).toBe('Database unavailable'));
  expect(result.current.items).toEqual([]);
  api.getListPage.mockResolvedValue(response());
  act(() => result.current.reload());
  await waitFor(() => expect(result.current.pagination?.totalElements).toBe(42));
});
it('renders the global result range and accessible page controls', () => {
  const next = vi.fn();
  render(
    <Pagination
      pagination={response(1).pagination}
      page={1}
      size={20}
      setPage={next}
      setSize={vi.fn()}
      label="vận đơn"
    />
  );
  expect(screen.getByRole('status')).toHaveTextContent('21–40 / 42 kết quả');
  fireEvent.click(screen.getByRole('button', { name: 'Trang sau vận đơn' }));
  expect(next).toHaveBeenCalledWith(2);
});

it('selects a company from a later catalog page without downloading the directory', async () => {
  const selected = vi.fn();
  api.getListPage.mockImplementation((_, p) =>
    Promise.resolve(
      response(p.page, 21, [
        { id: p.page ? 'B' : 'A', companyName: p.page ? 'Company B' : 'Company A' }
      ])
    )
  );
  render(
    <PagedSelect
      resource="companies"
      value=""
      label="doanh nghiệp"
      onSelect={selected}
      getLabel={(c) => c.companyName}
    />
  );
  expect(api.getListPage).not.toHaveBeenCalled();
  fireEvent.click(screen.getByRole('button', { name: 'doanh nghiệp' }));
  await screen.findByRole('button', { name: 'Company A' });
  fireEvent.click(screen.getByRole('button', { name: 'Trang sau doanh nghiệp' }));
  fireEvent.click(await screen.findByRole('button', { name: 'Company B' }));
  expect(selected).toHaveBeenCalledWith({ id: 'B', companyName: 'Company B' });
  expect(api.getListPage).toHaveBeenLastCalledWith(
    'companies',
    expect.objectContaining({ page: 1, size: 20 }),
    expect.any(Object)
  );
  fireEvent.click(screen.getByRole('button', { name: 'doanh nghiệp' }));
  fireEvent.change(screen.getByLabelText('Tìm doanh nghiệp'), {
    target: { value: 'branch search' }
  });
  await waitFor(() =>
    expect(api.getListPage).toHaveBeenLastCalledWith(
      'companies',
      expect.objectContaining({ page: 0, q: 'branch search' }),
      expect.any(Object)
    )
  );
});

it('keeps rows during refresh of the same page and clears them on a filter change', async () => {
  const { result, rerender } = renderHook(({ status }) => useRemoteList('shipments', { status }), {
    initialProps: { status: 'A' }
  });
  await waitFor(() => expect(result.current.items).toHaveLength(1));
  api.getListPage.mockImplementation(() => new Promise(() => {}));
  act(() => result.current.reload());
  await waitFor(() => expect(result.current.loading).toBe(true));
  expect(result.current.items).toHaveLength(1);
  rerender({ status: 'B' });
  expect(result.current.items).toEqual([]);
});
it('never displays the previous company summary while the next scope loads', async () => {
  const summary = vi
    .spyOn(api, 'getListSummary')
    .mockImplementation((_, filters) =>
      filters.customerId === 'A'
        ? Promise.resolve({ result: { total: 100 } })
        : new Promise(() => {})
    );
  const { result, rerender } = renderHook(
    ({ owner }) => useListSummary('payments', true, { customerId: owner }),
    { initialProps: { owner: 'A' } }
  );
  await waitFor(() => expect(result.current.data?.total).toBe(100));
  rerender({ owner: 'B' });
  expect(result.current.data).toBeNull();
  await waitFor(() => expect(summary).toHaveBeenLastCalledWith('payments', { customerId: 'B' }));
});

it('keeps unknown totals nullable and navigates using server hasNext', async () => {
  api.getListPage.mockImplementation((_, p) =>
    Promise.resolve({
      result: [{ id: 'row-' + p.page }],
      pagination: {
        page: p.page,
        size: 20,
        totalElements: null,
        totalPages: null,
        hasNext: p.page === 0,
        numberOfElements: 1
      }
    })
  );
  const { result } = renderHook(() => useRemoteList('shipments'));
  await waitFor(() => expect(result.current.pagination?.totalElements).toBeNull());
  act(() => result.current.setPage(1));
  await waitFor(() => expect(result.current.items[0]?.id).toBe('row-1'));
  expect(api.getListPage).toHaveBeenLastCalledWith(
    'shipments',
    expect.objectContaining({ includeTotal: false, page: 1 }),
    expect.any(Object)
  );
});
it('does not invent an exact result count when rendering a slice', () => {
  render(
    <Pagination
      pagination={{ totalElements: null, totalPages: null, hasNext: true, numberOfElements: 20 }}
      page={2}
      size={20}
      setPage={vi.fn()}
      label="kiện hàng"
    />
  );
  expect(screen.getByRole('status')).toHaveTextContent('Trang 3 · 20 dòng · còn trang sau');
  expect(screen.queryByLabelText('Số dòng kiện hàng')).not.toBeInTheDocument();
  expect(screen.getByRole('button', { name: 'Trang sau kiện hàng' })).toBeEnabled();
});

it('uses a server continuation for next/back and clears it when filters change', async () => {
  api.getListPage.mockImplementation((_, p) =>
    Promise.resolve({
      result: [{ id: p.after ? 'second' : 'first' }],
      pagination: {
        page: p.page,
        size: 20,
        totalElements: null,
        totalPages: null,
        hasNext: true,
        nextCursor: p.after ? 'cursor-2' : 'cursor-1'
      }
    })
  );
  const { result, rerender } = renderHook(({ status }) => useRemoteList('shipments', { status }), {
    initialProps: { status: 'A' }
  });
  await waitFor(() => expect(result.current.items[0]?.id).toBe('first'));
  act(() => result.current.setPage(1));
  await waitFor(() => expect(result.current.items[0]?.id).toBe('second'));
  expect(api.getListPage).toHaveBeenLastCalledWith(
    'shipments',
    expect.objectContaining({ page: 1, after: 'cursor-1', includeTotal: false }),
    expect.any(Object)
  );
  act(() => result.current.setPage(0));
  await waitFor(() => expect(result.current.items[0]?.id).toBe('first'));
  expect(api.getListPage.mock.calls.at(-1)[1]).not.toHaveProperty('after');
  rerender({ status: 'B' });
  await waitFor(() => expect(api.getListPage.mock.calls.at(-1)[1].status).toBe('B'));
  expect(api.getListPage.mock.calls.at(-1)[1]).not.toHaveProperty('after');
});
