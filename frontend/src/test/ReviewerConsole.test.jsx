import React from 'react';
import { fireEvent, render, screen, within } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import { afterEach, expect, it, vi } from 'vitest';
import { api } from '../services/api';
import { ThemeProvider } from '../context/ThemeContext';
import ConsoleLayout from '../shared/layout/ConsoleLayout';
import ReviewWorkspacePage from '../systems/review/ReviewWorkspacePage';

vi.mock('../context/AuthContext', async (original) => ({
  ...(await original()),
  useAuth: () => ({
    user: { username: 'reviewer', fullName: 'Nhân viên kiểm duyệt', role: 'REVIEWER' },
    logout: vi.fn(),
    demoIdentity: false
  })
}));
vi.mock('../systems/admin/features/recruitment/AdminApplicationsTab', () => ({
  default: () => <p>Danh sách hồ sơ ứng tuyển</p>
}));

afterEach(() => vi.restoreAllMocks());

it('uses internal chrome without operational links, alerts or shortcuts outside reviewer permissions', () => {
  const notifications = vi.spyOn(api, 'getNotifications');
  const { container } = render(
    <MemoryRouter initialEntries={['/review']}>
      <ThemeProvider>
        <ConsoleLayout>
          <ReviewWorkspacePage />
        </ConsoleLayout>
      </ThemeProvider>
    </MemoryRouter>
  );
  expect(screen.getByRole('heading', { level: 1 })).toHaveTextContent('Kiểm duyệt & chất lượng');
  const sidebar = container.querySelector('.sidebar');
  expect(within(sidebar).getByRole('link', { name: 'Kiểm duyệt & chất lượng' })).toHaveAttribute(
    'href',
    '/review'
  );
  expect(within(sidebar).queryByRole('link', { name: 'Vận đơn' })).not.toBeInTheDocument();
  expect(within(sidebar).queryByText('Vận hành đội xe')).not.toBeInTheDocument();
  expect(screen.queryByTitle(/Phát cảnh báo khẩn cấp/)).not.toBeInTheDocument();
  expect(screen.queryByTitle('Trung tâm thông báo & cảnh báo khẩn cấp')).not.toBeInTheDocument();
  fireEvent.keyDown(window, { key: 'k', ctrlKey: true });
  expect(screen.queryByRole('dialog', { name: /Tìm nhanh/ })).not.toBeInTheDocument();
  expect(notifications).not.toHaveBeenCalled();
  expect(screen.getByRole('button', { name: /Chuyển sang giao diện/ })).toBeInTheDocument();
});
