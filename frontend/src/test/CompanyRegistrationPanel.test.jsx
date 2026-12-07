import React from 'react';
import { it, expect, vi } from 'vitest';
import { fireEvent, render, screen } from '@testing-library/react';
import CompanyRegistrationPanel from '../systems/customer/shared/CompanyRegistrationPanel';
import { api } from '../services/api';
vi.mock('../services/api', () => ({ api: { getOwnCompanyApplication: vi.fn() } }));
it('collects company and representative evidence only at business registration', async () => {
  api.getOwnCompanyApplication.mockResolvedValue({ result: { status: 'NOT_REGISTERED' } });
  render(<CompanyRegistrationPanel/>);
  expect(await screen.findByLabelText('Tên pháp lý doanh nghiệp')).toBeInTheDocument();
  expect(screen.getByLabelText(/Giấy đăng ký kinh doanh/)).toBeInTheDocument();
  expect(screen.getByLabelText(/Hồ sơ đại diện/)).toBeInTheDocument();
  expect(screen.queryByLabelText(/Hợp đồng đã ký/)).not.toBeInTheDocument();
});
it('shows the cooperation step separately for an already verified company', async () => {
  api.getOwnCompanyApplication.mockResolvedValue({ result: { status: 'COMPANY_LINKED', company_name: 'QA doanh nghiệp', kyc_status: 'VERIFIED' } });
  const view=render(<CompanyRegistrationPanel/>);
  expect(await screen.findByText(/Doanh nghiệp QA doanh nghiệp đã được liên kết/)).toBeInTheDocument();
  expect(screen.queryByRole('button',{name:'Gửi đăng ký doanh nghiệp'})).not.toBeInTheDocument();
  fireEvent.click(screen.getByRole('button',{name:'Cập nhật đăng ký doanh nghiệp'}));
  expect(api.getOwnCompanyApplication).toHaveBeenCalled();
  view.unmount();
});
