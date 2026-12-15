import React from 'react';
import { act, fireEvent, render, screen } from '@testing-library/react';
import { afterEach, expect, it, vi } from 'vitest';
import { MemoryRouter } from 'react-router-dom';
import { api } from '../services/api';
import { useRemoteList } from '../hooks/usePagedList';
import Pagination from '../shared/components/pagination/Pagination';
import LoginPage from '../systems/public/features/auth/LoginPage';

const { login } = vi.hoisted(() => ({ login: vi.fn() }));
vi.mock('../context/AuthContext', () => ({
  useAuth: () => ({ login }),
  getDefaultPortalPath: () => '/review'
}));
afterEach(() => {
  vi.useRealTimers();
  vi.restoreAllMocks();
  login.mockReset();
});

function ListHarness() {
  const [q, setQ] = React.useState('');
  const list = useRemoteList('shipments', { q });
  return (
    <>
      <input aria-label="Tìm vận đơn" value={q} onChange={(e) => setQ(e.target.value)} />
      <Pagination {...list} />
      {list.items.map((item) => (
        <p key={item.id}>{item.id}</p>
      ))}
    </>
  );
}
it('waits for Retry-After before reloading a filtered list', async () => {
  vi.useFakeTimers();
  const request = vi
    .spyOn(api, 'getListPage')
    .mockRejectedValueOnce(
      Object.assign(new Error('Quá nhiều yêu cầu'), { status: 429, retryAt: Date.now() + 2000 })
    )
    .mockResolvedValue({
      result: [{ id: 'row-after-wait' }],
      pagination: { content: [{ id: 'row-after-wait' }], hasNext: false }
    });
  render(<ListHarness />);
  await act(async () => {
    await Promise.resolve();
  });
  expect(screen.getByRole('button', { name: /Thử lại sau/ })).toBeDisabled();
  fireEvent.change(screen.getByLabelText('Tìm vận đơn'), { target: { value: 'new filter' } });
  await act(async () => {
    await vi.advanceTimersByTimeAsync(1900);
  });
  expect(request).toHaveBeenCalledTimes(1);
  await act(async () => {
    await vi.advanceTimersByTimeAsync(200);
  });
  expect(request).toHaveBeenCalledTimes(2);
  expect(screen.getByText('row-after-wait')).toBeInTheDocument();
});
it('does not automatically resubmit login when the cooldown ends', async () => {
  vi.useFakeTimers();
  login.mockRejectedValueOnce(
    Object.assign(new Error('Vui lòng chờ'), { status: 429, retryAt: Date.now() + 2000 })
  );
  render(
    <MemoryRouter>
      <LoginPage />
    </MemoryRouter>
  );
  fireEvent.change(screen.getByPlaceholderText('Nhập tên đăng nhập hoặc email...'), {
    target: { value: 'reviewer' }
  });
  fireEvent.change(screen.getByPlaceholderText('Nhập mật khẩu của bạn...'), {
    target: { value: 'test-password' }
  });
  fireEvent.click(screen.getByRole('button', { name: 'Đăng Nhập' }));
  await act(async () => {
    await Promise.resolve();
  });
  expect(screen.getByRole('button', { name: 'Đăng Nhập' })).toBeDisabled();
  await act(async () => {
    await vi.advanceTimersByTimeAsync(2100);
  });
  expect(screen.getByRole('button', { name: 'Đăng Nhập' })).not.toBeDisabled();
  expect(login).toHaveBeenCalledTimes(1);
});
