import React from 'react';
import { fireEvent, render, screen, within } from '@testing-library/react';
import { it, expect, vi } from 'vitest';
import AccountRolePicker from '../systems/admin/features/governance/AccountRolePicker';
import { businessRole, scopedProfile } from '../config/businessRoles';

const names = [
  'ADMIN',
  'OPERATOR',
  'REVIEWER',
  'DISPATCHER',
  'SAFETY_MANAGER',
  'ESG_AUDITOR',
  'SHIPPER',
  'HUB_MANAGER',
  'HUB_AUDITOR',
  'DRIVER',
  'HUB_SHIPPER',
  'CUSTOMER'
];
const catalogue = names.map((name) => ({ name, businessRole: businessRole(name) }));
it('offers exactly five real roles and saves OPERATOR only after confirmation', () => {
  const save = vi.fn();
  render(<AccountRolePicker confirm value="DRIVER" catalogue={catalogue} onChange={save} />);
  const roles = screen.getByRole('combobox', { name: 'Vai trò nghiệp vụ' });
  expect(
    within(roles)
      .getAllByRole('option')
      .map((option) => option.value)
  ).toEqual(['ADMIN', 'OPERATOR', 'REVIEWER', 'DRIVER', 'CUSTOMER']);
  expect(screen.queryByRole('combobox', { name: 'Phạm vi công việc' })).not.toBeInTheDocument();
  fireEvent.change(roles, { target: { value: 'OPERATOR' } });
  expect(save).not.toHaveBeenCalled();
  fireEvent.click(screen.getByRole('button', { name: 'Lưu phân quyền' }));
  expect(save).toHaveBeenCalledWith('OPERATOR');
});
it('preserves a legacy auditor until an admin explicitly saves a new role', () => {
  const save = vi.fn();
  render(<AccountRolePicker confirm value="ESG_AUDITOR" catalogue={catalogue} onChange={save} />);
  const roles = screen.getByRole('combobox', { name: 'Vai trò nghiệp vụ' });
  expect(roles).toHaveValue('ESG_AUDITOR');
  expect(screen.getByRole('option', { name: 'Vai trò cũ: ESG_AUDITOR' })).toBeDisabled();
  expect(save).not.toHaveBeenCalled();
  fireEvent.change(roles, { target: { value: 'OPERATOR' } });
  expect(save).not.toHaveBeenCalled();
  fireEvent.click(screen.getByRole('button', { name: 'Lưu phân quyền' }));
  expect(save).toHaveBeenCalledWith('OPERATOR');
});
it('does not invent roles absent from the server catalogue', () => {
  render(
    <AccountRolePicker
      value="DRIVER"
      catalogue={[{ name: 'DRIVER' }, { name: 'DISPATCHER', businessRole: 'OPERATOR' }]}
      onChange={vi.fn()}
    />
  );
  expect(screen.queryByRole('option', { name: 'Điều hành' })).not.toBeInTheDocument();
});
it('keeps existing hub, line-haul and warehouse assignments distinct', () => {
  expect(scopedProfile('OPERATOR', 'H1')).toBe('HUB_MANAGER');
  expect(scopedProfile('DRIVER', 'H1', 'S1')).toBe('HUB_SHIPPER');
  expect(scopedProfile('DRIVER')).toBe('DRIVER');
  expect(scopedProfile('SHIPPER', 'H1', 'S1')).toBe('SHIPPER');
});
