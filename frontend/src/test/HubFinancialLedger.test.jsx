import React from 'react';
import { render, screen, fireEvent, waitFor } from '@testing-library/react';
import { it, expect, vi } from 'vitest';
import HubFinancialLedger from '../systems/hub/features/earnings/HubFinancialLedger';
const shipper = {
  shipperCode: 'S',
  hubCode: 'H',
  fullName: 'Tài xế thử',
  codHoldingVnd: 120000,
  codCollectedQrTodayVnd: 0,
  codRemittedTodayVnd: 0
};
it('shows saved receipt states and requests settlement without computing from page rows', async () => {
  const settle = vi.fn().mockResolvedValue({ settlementCode: 'NEW' });
  render(
    <HubFinancialLedger
      shipper={shipper}
      onSettle={settle}
      remittances={[
        {
          shipperCode: 'S',
          receiptCode: 'R1',
          remittedAmountVnd: 120000,
          confirmationStatus: 'PENDING_CONFIRMATION'
        }
      ]}
      settlements={[
        { shipperCode: 'S', settlementCode: 'ST1', deliveredPodCount: 23, totalEarnedVnd: 900000 }
      ]}
    />
  );
  expect(screen.getByText(/R1.*Chờ Điều hành xác nhận/)).toBeInTheDocument();
  expect(screen.getByText(/ST1.*23 POD/)).toBeInTheDocument();
  fireEvent.click(screen.getByRole('button', { name: 'Lập phiếu đối soát ca từ DB' }));
  await waitFor(() => expect(settle).toHaveBeenCalledWith(shipper));
});
it('keeps COD debt displayed after submitting a request and sends the server a scope, not a page-derived amount', async () => {
  const remit = vi.fn().mockResolvedValue({ confirmationStatus: 'PENDING_CONFIRMATION' });
  render(<HubFinancialLedger shipper={shipper} onRemit={remit} />);
  fireEvent.click(screen.getByRole('button', { name: 'Gửi yêu cầu nộp COD' }));
  await waitFor(() =>
    expect(remit).toHaveBeenCalledWith(
      expect.objectContaining({ hubCode: 'H', shipperCode: 'S', paymentChannel: 'HUB_CASHIER' })
    )
  );
  expect(remit.mock.calls[0][0]).not.toHaveProperty('remittedAmountVnd');
  expect(screen.getByText(/Yêu cầu nộp COD chưa xóa công nợ/)).toBeInTheDocument();
  expect(screen.getByText(/120.000/)).toBeInTheDocument();
});
