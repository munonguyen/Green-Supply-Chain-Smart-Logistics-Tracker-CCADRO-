import React from 'react';
import { fireEvent, render, screen } from '@testing-library/react';
import { beforeEach, expect, it, vi } from 'vitest';
import PasswordSetup from '../shared/components/account/PasswordSetup';

const auth = vi.hoisted(() => ({ changeOwnPassword: vi.fn(), logout: vi.fn() }));
vi.mock('../context/AuthContext', () => ({ useAuth: () => auth }));
beforeEach(() => vi.resetAllMocks());

it('keeps setup open when the server has not confirmed rotation', async () => {
  auth.changeOwnPassword.mockRejectedValue(new Error('Chưa xác nhận đổi mật khẩu.'));
  render(<PasswordSetup />);
  fireEvent.change(screen.getByLabelText('Mật khẩu hiện tại'), {
    target: { value: 'temporary-fixture-credential' }
  });
  fireEvent.change(screen.getByLabelText('Mật khẩu mới'), {
    target: { value: 'replacement-fixture-password' }
  });
  fireEvent.change(screen.getByLabelText('Xác nhận mật khẩu mới'), {
    target: { value: 'replacement-fixture-password' }
  });
  fireEvent.click(screen.getByRole('button', { name: 'Đổi mật khẩu' }));
  expect(await screen.findByRole('alert')).toHaveTextContent('Chưa xác nhận đổi mật khẩu.');
  expect(auth.changeOwnPassword).toHaveBeenCalledWith(
    'temporary-fixture-credential',
    'replacement-fixture-password'
  );
  expect(screen.getByRole('heading', { name: 'Đổi mật khẩu khởi tạo' })).toBeVisible();
});

it('does not submit mismatched confirmation', async () => {
  render(<PasswordSetup />);
  fireEvent.change(screen.getByLabelText('Mật khẩu hiện tại'), {
    target: { value: 'temporary-fixture-credential' }
  });
  fireEvent.change(screen.getByLabelText('Mật khẩu mới'), {
    target: { value: 'replacement-fixture-password' }
  });
  fireEvent.change(screen.getByLabelText('Xác nhận mật khẩu mới'), {
    target: { value: 'another-fixture-password' }
  });
  fireEvent.click(screen.getByRole('button', { name: 'Đổi mật khẩu' }));
  expect(await screen.findByRole('alert')).toHaveTextContent('không khớp');
  expect(auth.changeOwnPassword).not.toHaveBeenCalled();
});
