import React from 'react';
import { render, screen, fireEvent } from '@testing-library/react';
import { afterEach, beforeEach, it, expect, vi } from 'vitest';
import PaymentCheckoutExperience from '../systems/customer/shared/PaymentCheckoutExperience';
import { api } from '../services/api';
const invoice = {
  transactionCode: 'PAY-QA',
  invoiceNumber: 'INV-QA',
  shipmentCode: 'SHIP-QA',
  totalAmountVnd: 1000000
};
const journey = {
  observedAt: new Date().toISOString(),
  invoice: {
    transaction_code: 'PAY-QA',
    invoice_number: 'INV-QA',
    payment_status: 'PENDING',
    total_amount_vnd: 1000000,
    base_freight_vnd: 900000,
    green_esg_discount_vnd: 0,
    vat_amount_vnd: 100000
  },
  contractApproved: true,
  gatewayConfigured: true,
  canCheckout: true,
  contract: { review_status: 'APPROVED' },
  email: {},
  paymentEvidenceAvailable: false
};
beforeEach(() => {
  vi.spyOn(api, 'getPaymentJourney').mockResolvedValue({ result: journey });
  vi.spyOn(api, 'getPaymentEvidence').mockResolvedValue({
    result: { receipt_pdf_base64: btoa('%PDF-QA') }
  });
});
afterEach(() => vi.restoreAllMocks());
it('shows server invoice and contract stages without loading PDF archives on open', async () => {
  render(
    <PaymentCheckoutExperience
      invoice={invoice}
      user={{ companyName: 'QA Company' }}
      onClose={vi.fn()}
    />
  );
  expect(await screen.findByText('1.000.000 ₫')).toBeInTheDocument();
  expect(await screen.findByRole('button', { name: /Tiếp tục với PayOS/ })).toBeEnabled();
  expect(screen.getByText('Đã thẩm định độc lập')).toBeInTheDocument();
  expect(api.getPaymentEvidence).not.toHaveBeenCalled();
  expect(screen.queryByText(/Kafka|offset|commitSync/)).not.toBeInTheDocument();
});
it('keeps checkout disabled when contract approval or provider configuration is missing', async () => {
  api.getPaymentJourney.mockResolvedValue({
    result: {
      ...journey,
      canCheckout: false,
      contractApproved: false,
      gatewayConfigured: false,
      contract: { review_status: 'PENDING_REVIEW' }
    }
  });
  render(<PaymentCheckoutExperience invoice={invoice} user={{}} onClose={vi.fn()} />);
  expect(await screen.findByText('Đang thẩm định bản ký')).toBeInTheDocument();
  expect(screen.getByRole('button', { name: /Tiếp tục với PayOS/ })).toBeDisabled();
  expect(screen.getByText(/Cổng PayOS đang chờ cấu hình/)).toBeInTheDocument();
});
it('distinguishes provider acceptance from delivered email and does not invent payment proof', async () => {
  api.getPaymentJourney.mockResolvedValue({
    result: {
      ...journey,
      paymentEvidenceAvailable: true,
      invoice: { ...journey.invoice, payment_status: 'PAID' },
      email: { inbox_status: 'PROVIDER_ACCEPTED' }
    }
  });
  render(<PaymentCheckoutExperience invoice={invoice} user={{}} onClose={vi.fn()} />);
  expect(await screen.findByText('Nhà cung cấp đã tiếp nhận')).toBeInTheDocument();
  expect(screen.queryByText('Đã xác nhận giao email')).not.toBeInTheDocument();
  expect(api.getPaymentEvidence).not.toHaveBeenCalled();
  expect(screen.queryByRole('button', { name: /Tiếp tục với PayOS/ })).not.toBeInTheDocument();
});
it('shows a support trace ID on failure and supports escape to close', async () => {
  const close = vi.fn();
  api.getPaymentJourney.mockRejectedValue(
    Object.assign(new Error('Tạm thời chưa lấy được hóa đơn'), { traceId: 'a'.repeat(32) })
  );
  render(<PaymentCheckoutExperience invoice={invoice} user={{}} onClose={close} />);
  expect(await screen.findByRole('alert')).toHaveTextContent('a'.repeat(32));
  fireEvent.keyDown(window, { key: 'Escape' });
  expect(close).toHaveBeenCalledOnce();
});
it('shows unknown provider state and reconciles without creating a replacement charge', async () => {
  api.getPaymentJourney.mockResolvedValue({ result: { ...journey, canCheckout: false, canReconcile: true,
    needsReconciliation: true, provider: { provider_state: 'UNKNOWN' } } });
  const reconcile = vi.spyOn(api, 'reconcilePayment').mockResolvedValue({ result: {} });
  const checkout = vi.spyOn(api, 'createPaymentCheckoutSession');
  render(<PaymentCheckoutExperience invoice={invoice} user={{}} onClose={vi.fn()} />);
  expect(await screen.findByText(/Chưa rõ kết quả từ PayOS/)).toBeInTheDocument();
  fireEvent.click(screen.getByRole('button', { name: 'Đối soát PayOS' }));
  expect(reconcile).toHaveBeenCalledWith('PAY-QA');
  expect(checkout).not.toHaveBeenCalled();
});
it('does not offer to collect money for a cancelled invoice', async () => {
  api.getPaymentJourney.mockResolvedValue({ result: { ...journey, canCheckout: false,
    invoice: { ...journey.invoice, payment_status: 'CANCELLED' } } });
  render(<PaymentCheckoutExperience invoice={invoice} user={{}} onClose={vi.fn()} />);
  expect(await screen.findByText('Hóa đơn đã hủy')).toBeInTheDocument();
  expect(screen.queryByRole('button', { name: /Tiếp tục với PayOS/ })).not.toBeInTheDocument();
});
