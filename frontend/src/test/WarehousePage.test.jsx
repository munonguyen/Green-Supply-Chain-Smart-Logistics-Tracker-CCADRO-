import React from 'react';
import { render, screen, fireEvent } from '@testing-library/react';
import { beforeEach, describe, it, expect, vi } from 'vitest';
import WarehousePage from '../systems/operations/features/warehouses/WarehousePage';
import { api } from '../services/api';
vi.mock('../context/AuthContext', () => ({
  useAuth: () => ({ user: { role: 'OPERATOR', username: 'checker' } })
}));
vi.mock('../services/api', () => ({
  api: { warehouseList: vi.fn(), warehouseDetail: vi.fn(), warehouseMutation: vi.fn() }
}));
const page = (content) => ({
  result: { content, page: 0, totalElements: content.length, totalPages: 1, hasNext: false }
});
describe('Warehouse source and independent receiving UI', () => {
  beforeEach(() => {
    vi.clearAllMocks();
    api.warehouseList.mockImplementation((path) =>
      Promise.resolve(
        page(
          path === 'warehouses'
            ? [
                {
                  code: 'WMS-1',
                  authority: 'EXTERNAL',
                  owner_customer_id: 'OWNER',
                  externalVerificationConfigured: false
                }
              ]
            : []
        )
      )
    );
  });
  it('shows unavailable external verification and blocks document import', async () => {
    render(<WarehousePage />);
    fireEvent.click(await screen.findByRole('button', { name: /WMS-1/ }));
    expect(await screen.findByText('WMS là nguồn tồn chính')).toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Nhận phiếu WMS' })).toBeDisabled();
    expect(screen.queryByRole('button', { name: 'Nhập kho' })).not.toBeInTheDocument();
  });
  it('surfaces backend failures instead of fabricating inventory', async () => {
    api.warehouseList.mockRejectedValue(new Error('Nguồn kho chưa sẵn sàng'));
    render(<WarehousePage />);
    expect(await screen.findByRole('alert')).toHaveTextContent('Nguồn kho chưa sẵn sàng');
    expect(screen.queryByText('SKU-1')).not.toBeInTheDocument();
  });
  it('requires physical receiving quantities and evidence rather than prefilled declarations', async () => {
    render(<WarehousePage />);
    fireEvent.click(screen.getByRole('button', { name: 'Nhận tại hub' }));
    expect(screen.getByLabelText('Số kiện thực nhận')).toHaveValue(null);
    expect(screen.getByLabelText('Khối lượng thực nhận (kg)')).toHaveValue(null);
    expect(screen.getByLabelText('Tham chiếu biên bản nhận')).toBeRequired();
  });
});
