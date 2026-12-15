import React from 'react';
import { fireEvent, render, screen } from '@testing-library/react';
import { MemoryRouter, useLocation } from 'react-router-dom';
import { afterEach, expect, it, vi } from 'vitest';
import { AuthProvider, useAuth } from '../context/AuthContext';
import { ThemeProvider } from '../context/ThemeContext';
import UserAccountMenu from '../shared/components/account/UserAccountMenu';
import { api } from '../services/api';

function Session() {
  const { user } = useAuth();
  const location = useLocation();
  return <><span data-testid="current-user">{user?.username}</span><span data-testid="current-path">{location.pathname}</span><UserAccountMenu /></>;
}
afterEach(() => { vi.restoreAllMocks(); vi.unstubAllGlobals(); });
it('keeps the authenticated page and reports an unconfirmed logout without pretending success', async () => {
  const values = new Map([
    ['ccadro_user', JSON.stringify({ username: 'ops', fullName: 'Nhân viên test', role: 'OPERATOR' })],
    ['ccadro_token', 'opaque-access']
  ]);
  Object.defineProperty(window, 'localStorage', { configurable: true, value: {
    getItem: key => values.get(key) ?? null, setItem: (key,value) => values.set(key,value), removeItem: key => values.delete(key)
  }});
  vi.spyOn(api, 'logout').mockRejectedValue(Object.assign(new Error('Chưa xác nhận đăng xuất. Vui lòng thử lại.'), {status:503}));
  render(<MemoryRouter initialEntries={['/portal']}><ThemeProvider><AuthProvider><Session /></AuthProvider></ThemeProvider></MemoryRouter>);
  fireEvent.click(screen.getByTestId('user-avatar-trigger'));
  fireEvent.click(screen.getByRole('menuitem', {name: /đăng xuất/i}));
  expect(await screen.findByRole('alert')).toHaveTextContent('Chưa xác nhận đăng xuất');
  expect(screen.getByTestId('current-path')).toHaveTextContent('/portal');
  expect(screen.getByTestId('current-user')).toHaveTextContent('ops');
  expect(values.get('ccadro_token')).toBe('opaque-access');
});
