import React from 'react';
import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import { afterEach, expect, it, vi } from 'vitest';
import { api } from '../services/api';
import LiveCustomerDrivers, {
  LiveCustomerDriverDialog
} from '../systems/customer/features/portal/panels/LiveCustomerDrivers';

const driver = {
  id: '00000000-0000-0000-0000-000000000001',
  fullName: 'Tài xế thật',
  driverCode: 'D-01',
  licenseClass: 'CE',
  liveStatus: 'AVAILABLE'
};
afterEach(() => vi.restoreAllMocks());
it('shows only public source fields and uses the real paged driver id to send a review', async () => {
  vi.spyOn(api, 'getDriverReviews').mockResolvedValue({ code: 1000, result: [] });
  const submit = vi.spyOn(api, 'submitDriverReview').mockResolvedValue({
    code: 1000,
    result: {
      id: 'review-1',
      driverId: driver.id,
      authorName: 'Khách thử',
      rating: 2,
      comment: 'Giao hàng chậm',
      handlingStatus: 'OPEN',
      createdAt: '2026-12-14T10:00:00Z'
    }
  });
  render(<LiveCustomerDriverDialog driver={driver} authorName="Khách thử" onClose={vi.fn()} />);
  await screen.findByText('Chưa có đánh giá.');
  expect(screen.queryByText(/310|99.2%|36500|14\/05\/1988/)).not.toBeInTheDocument();
  fireEvent.change(screen.getByLabelText('Điểm đánh giá'), { target: { value: '2' } });
  fireEvent.change(screen.getByLabelText('Nhận xét'), { target: { value: 'Giao hàng chậm' } });
  fireEvent.click(screen.getByRole('button', { name: 'Gửi đánh giá' }));
  await screen.findByText('Đã lưu đánh giá. Bộ phận kiểm duyệt sẽ tiếp nhận phản hồi.');
  expect(submit).toHaveBeenCalledWith(driver.id, {
    authorName: 'Khách thử',
    rating: 2,
    comment: 'Giao hàng chậm'
  });
  expect(screen.getByText(/2.00\/5/)).toBeInTheDocument();
});
it('does not invent success and requires a read check after an uncertain write', async () => {
  vi.spyOn(api, 'getDriverReviews').mockResolvedValue({ code: 1000, result: [] });
  const submit = vi
    .spyOn(api, 'submitDriverReview')
    .mockRejectedValue(Object.assign(new Error('Upstream unavailable'), { status: 503 }));
  render(<LiveCustomerDriverDialog driver={driver} authorName="Khách thử" onClose={vi.fn()} />);
  await screen.findByText('Chưa có đánh giá.');
  fireEvent.click(screen.getByRole('button', { name: 'Gửi đánh giá' }));
  await screen.findByText(/Chưa xác nhận kết quả gửi/);
  expect(screen.getByRole('button', { name: 'Gửi đánh giá' })).toBeDisabled();
  expect(submit).toHaveBeenCalledTimes(1);
  fireEvent.click(screen.getByRole('button', { name: 'Tải lại đánh giá' }));
  await waitFor(() =>
    expect(screen.getByRole('button', { name: 'Gửi đánh giá' })).not.toBeDisabled()
  );
  expect(submit).toHaveBeenCalledTimes(1);
});
it('does not offer customer-side driver provisioning or fictional metrics', () => {
  render(
    <LiveCustomerDrivers
      list={{ items: [driver], loading: false }}
      search=""
      setSearch={vi.fn()}
      status="ALL"
      setStatus={vi.fn()}
      onSelect={vi.fn()}
    />
  );
  expect(screen.getByText('Tài xế thật')).toBeInTheDocument();
  expect(
    screen.queryByRole('button', { name: /Thêm Hồ Sơ|Phân công|Ngưng hoạt động/ })
  ).not.toBeInTheDocument();
  expect(screen.queryByText(/4.95|240|99.1/)).not.toBeInTheDocument();
});
