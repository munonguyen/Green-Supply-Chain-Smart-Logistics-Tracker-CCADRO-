import React from 'react';
import { fireEvent, render, screen } from '@testing-library/react';
import { afterEach, beforeEach, expect, it, vi } from 'vitest';
import { MemoryRouter } from 'react-router-dom';
import { api } from '../services/api';
import CareersApplyPage from '../systems/public/features/careers/CareersApplyPage';

beforeEach(() => {
  vi.stubEnv('VITE_DEMO_MODE', 'false');
});
afterEach(() => {
  vi.restoreAllMocks();
  vi.unstubAllEnvs();
});
it('shows a failed catalogue and never invents public openings in live mode', async () => {
  vi.spyOn(api, 'getCareerOpenings').mockRejectedValue(new Error('Danh mục đang gián đoạn'));
  render(
    <MemoryRouter>
      <CareersApplyPage />
    </MemoryRouter>
  );
  expect(await screen.findByText('Danh mục đang gián đoạn')).toBeInTheDocument();
  expect(screen.queryAllByRole('button', { name: /^Ứng tuyển:/ })).toHaveLength(0);
  expect(screen.getByRole('button', { name: /Gửi Hồ Sơ/ })).toBeDisabled();
});
it('does not produce a local receipt when a non-driver application fails on the server', async () => {
  vi.spyOn(api, 'getCareerOpenings').mockResolvedValue({
    result: [{ roleCode: 'OPERATOR', roleTitle: 'Điều hành thử nghiệm', activeBranches: [] }]
  });
  const submit = vi
    .spyOn(api, 'submitPublicApplication')
    .mockRejectedValue(Object.assign(new Error('Chưa lưu trên máy chủ'), { status: 503 }));
  render(
    <MemoryRouter>
      <CareersApplyPage />
    </MemoryRouter>
  );
  await screen.findByRole('button', { name: 'Ứng tuyển: Điều hành thử nghiệm' });
  fireEvent.change(screen.getByPlaceholderText('VD: Đỗ Văn Khải'), {
    target: { value: 'Ứng viên thử' }
  });
  fireEvent.change(screen.getByPlaceholderText('khai.driver@gmail.com'), {
    target: { value: 'candidate@example.invalid' }
  });
  fireEvent.change(screen.getByPlaceholderText('0912-345-678'), {
    target: { value: '0901234567' }
  });
  fireEvent.change(screen.getByLabelText(/Số CCCD/), { target: { value: '079090001234' } });
  fireEvent.submit(screen.getByRole('form', { name: 'Hồ sơ ứng tuyển' }));
  expect(await screen.findByText('Chưa lưu trên máy chủ')).toBeInTheDocument();
  expect(submit).toHaveBeenCalledTimes(1);
  expect(screen.queryByTestId('receipt-app-code')).not.toBeInTheDocument();
});
