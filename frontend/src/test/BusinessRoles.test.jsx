import React from 'react';
import { fireEvent, render, screen, within } from '@testing-library/react';
import { it, expect, vi } from 'vitest';
import AccountRolePicker from '../systems/admin/features/governance/AccountRolePicker';
import { businessRole, scopedProfile } from '../config/businessRoles';

const names = ['ADMIN', 'OPERATOR', 'DISPATCHER', 'SAFETY_MANAGER', 'ESG_AUDITOR', 'SHIPPER',
  'HUB_MANAGER', 'HUB_AUDITOR', 'DRIVER', 'HUB_SHIPPER', 'CUSTOMER'];
it('shows four business groups and saves the selected specialist only after confirmation', () => {
  const save = vi.fn();
  render(<AccountRolePicker confirm value="DRIVER" catalogue={names.map(name => ({ name, businessRole: businessRole(name) }))} onChange={save} />);
  const groups = screen.getByRole('combobox', { name: 'Vai trò nghiệp vụ' });
  expect(within(groups).getAllByRole('option')).toHaveLength(4);
  fireEvent.change(groups, { target: { value: 'OPERATOR' } });
  const profiles = screen.getByRole('combobox', { name: 'Phạm vi công việc' });
  expect(profiles).toHaveValue('DISPATCHER');
  fireEvent.change(profiles, { target: { value: 'HUB_AUDITOR' } });
  expect(save).not.toHaveBeenCalled();
  fireEvent.click(screen.getByRole('button', { name: 'Lưu phân quyền' }));
  expect(save).toHaveBeenCalledWith('HUB_AUDITOR');
});
it('keeps hub, line-haul and warehouse assignments distinct', () => {
  expect(scopedProfile('OPERATOR', 'H1')).toBe('HUB_MANAGER');
  expect(scopedProfile('DRIVER', 'H1', 'S1')).toBe('HUB_SHIPPER');
  expect(scopedProfile('DRIVER')).toBe('DRIVER');
  expect(scopedProfile('SHIPPER', 'H1', 'S1')).toBe('SHIPPER');
});
