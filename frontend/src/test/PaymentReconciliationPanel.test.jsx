import React from 'react';
import { render, screen, fireEvent, waitFor } from '@testing-library/react';
import { afterEach, it, expect, vi } from 'vitest';
import PaymentReconciliationPanel from '../systems/admin/shared/PaymentReconciliationPanel';
import { api } from '../services/api';
afterEach(() => vi.restoreAllMocks());
it('requires loading the current invoice and blocks internal cancellation of a provider order', async () => {
  vi.spyOn(api, 'getPaymentJourney').mockResolvedValue({ result: {
    invoice: { payment_status: 'PENDING', total_amount_vnd: 1000, invoice_number: 'INV-QA' },
    hasProviderOrder: true, canReconcile: true
  } });
  render(<PaymentReconciliationPanel />);
  fireEvent.change(screen.getByLabelText('Mã giao dịch'), { target: { value: 'PAY-QA' } });
  fireEvent.click(screen.getByRole('button', { name: 'Tải hóa đơn' }));
  await screen.findByText('INV-QA');
  fireEvent.change(screen.getByLabelText('Nghiệp vụ'), { target: { value: 'CANCEL' } });
  expect(screen.getByRole('button', { name: 'Lưu chứng từ đã kiểm tra' })).toBeDisabled();
  expect(screen.getByRole('button', { name: /Đối soát PayOS bằng lệnh hiện có/ })).toBeEnabled();
});
it('records a documented external refund and cannot act on an edited invoice code', async () => {
  vi.spyOn(api, 'getPaymentJourney').mockResolvedValue({ result: {
    invoice: { payment_status: 'PAID', total_amount_vnd: 1000, invoice_number: 'INV-QA' }
  } });
  const refund = vi.spyOn(api, 'refundPayment').mockResolvedValue({ result: {} });
  render(<PaymentReconciliationPanel />);
  fireEvent.change(screen.getByLabelText('Mã giao dịch'), { target: { value: 'PAY-QA' } });
  fireEvent.click(screen.getByRole('button', { name: 'Tải hóa đơn' }));
  await screen.findByText('INV-QA');
  fireEvent.change(screen.getByLabelText('Nghiệp vụ'), { target: { value: 'REFUND' } });
  fireEvent.change(screen.getByLabelText('Mã chứng từ ngân hàng'), { target: { value: 'BANK-QA' } });
  fireEvent.change(screen.getByLabelText('Số tiền đối soát (VND)'), { target: { value: '1000' } });
  fireEvent.change(screen.getByLabelText('Lý do / ghi chú'), { target: { value: 'Đã kiểm tra sao kê' } });
  fireEvent.click(screen.getByRole('button', { name: 'Lưu chứng từ đã kiểm tra' }));
  await waitFor(() => expect(refund).toHaveBeenCalledWith('PAY-QA', {
    reason: 'Đã kiểm tra sao kê', refundReference: 'BANK-QA', refundedAmountVnd: 1000
  }));
  fireEvent.change(screen.getByLabelText('Mã giao dịch'), { target: { value: 'PAY-OTHER' } });
  expect(screen.getByRole('button', { name: 'Lưu chứng từ đã kiểm tra' })).toBeDisabled();
});
