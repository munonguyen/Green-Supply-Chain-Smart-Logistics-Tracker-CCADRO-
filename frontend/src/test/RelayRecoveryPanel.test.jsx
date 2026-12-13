import React from 'react';
import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import { beforeEach, expect, it, vi } from 'vitest';
import RelayRecoveryPanel from '../systems/admin/features/observability/RelayRecoveryPanel';
import { api } from '../services/api';
vi.mock('../services/api', () => ({
  api: { getFailedRelayEvents: vi.fn(), retryRelayEvent: vi.fn() }
}));
beforeEach(() => vi.resetAllMocks());
const row = {
  id: 'event-1',
  aggregate_type: 'TRACKING_ALERT',
  event_type: 'DEVIATION_RED',
  last_error: 'Broker unavailable'
};
async function openPanel() {
  const view = render(<RelayRecoveryPanel />);
  expect(api.getFailedRelayEvents).not.toHaveBeenCalled();
  const details = view.container.querySelector('details');
  details.open = true;
  fireEvent(details, new Event('toggle'));
  await screen.findByText('DEVIATION_RED');
  fireEvent.click(screen.getByRole('button', { name: 'Phát lại' }));
  fireEvent.change(screen.getByRole('textbox', { name: 'Lý do phát lại' }), {
    target: { value: 'Đã kiểm tra broker' }
  });
}
it('fetches only when opened and preserves errors without claiming replay succeeded', async () => {
  api.getFailedRelayEvents.mockResolvedValue({ result: [row] });
  api.retryRelayEvent.mockRejectedValue(new Error('Không có quyền'));
  await openPanel();
  fireEvent.click(screen.getByRole('button', { name: 'Xếp hàng phát lại' }));
  expect(await screen.findByRole('alert')).toHaveTextContent('Không có quyền');
  expect(screen.getByRole('dialog')).toBeInTheDocument();
  expect(screen.queryByRole('status')).not.toBeInTheDocument();
});
it('submits the scoped event and reason then refreshes the server list', async () => {
  api.getFailedRelayEvents
    .mockResolvedValueOnce({ result: [row] })
    .mockResolvedValue({ result: [] });
  api.retryRelayEvent.mockResolvedValue({ message: 'Đã xếp hàng; chưa xác nhận xử lý' });
  await openPanel();
  fireEvent.click(screen.getByRole('button', { name: 'Xếp hàng phát lại' }));
  await waitFor(() => expect(screen.queryByRole('dialog')).not.toBeInTheDocument());
  expect(api.retryRelayEvent).toHaveBeenCalledWith(
    'TRACKING_ALERT',
    'event-1',
    'Đã kiểm tra broker'
  );
  expect(screen.getByRole('status')).toHaveTextContent('Đã xếp hàng');
  expect(await screen.findByText('Không có sự kiện phát lỗi.')).toBeInTheDocument();
});
