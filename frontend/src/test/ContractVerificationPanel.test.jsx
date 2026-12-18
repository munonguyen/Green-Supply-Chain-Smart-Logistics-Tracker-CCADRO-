import React from 'react';
import { describe, expect, it, vi, beforeEach } from 'vitest';
import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import ContractVerificationPanel from '../systems/customer/shared/ContractVerificationPanel';
import { api } from '../services/api';

vi.mock('../services/api', () => ({
  api: {
    getContractVerification: vi.fn(),
    submitContractVerification: vi.fn(),
    getIssuedContract: vi.fn(),
    acknowledgeContractReceipt: vi.fn()
  }
}));
beforeEach(() => vi.resetAllMocks());

it('waits for actual email or portal delivery before showing submission fields', async () => {
  api.getContractVerification.mockResolvedValue({
    result: { status: 'INVITED', email_status: 'PUBLISHED' }
  });
  render(<ContractVerificationPanel number="HD-TEST" user={{ role: 'CUSTOMER' }} />);
  expect(await screen.findByText('Đã phát hành · chờ nhận hợp đồng')).toBeInTheDocument();
  expect(screen.queryByLabelText(/Họ tên người ký/)).not.toBeInTheDocument();
});

describe('company contract submission', () => {
  it('returns only the signed contract with the issued digest and keeps it pending confirmation', async () => {
    api.getContractVerification
      .mockResolvedValueOnce({
        result: {
          status: 'INVITED',
          email_status: 'SENT',
          document_sha256: 'a'.repeat(64),
          approved_representative_name: 'Nguyễn Đại Diện'
        }
      })
      .mockResolvedValue({ result: { status: 'PENDING_REVIEW' } });
    api.submitContractVerification.mockResolvedValue({ result: { status: 'PENDING_REVIEW' } });
    render(<ContractVerificationPanel number="HD-TEST" user={{ role: 'CUSTOMER' }} />);
    expect(await screen.findByText('Nguyễn Đại Diện')).toBeInTheDocument();
    expect(screen.queryByLabelText(/Hồ sơ đại diện/)).not.toBeInTheDocument();
    const file = new File(['%PDF-1.7 test'], 'contract.pdf', { type: 'application/pdf' });
    fireEvent.change(screen.getByLabelText(/Hợp đồng đã ký/), { target: { files: [file] } });
    fireEvent.submit(
      screen.getByRole('button', { name: 'Gửi lại hợp đồng có chữ ký' }).closest('form')
    );
    await waitFor(() =>
      expect(api.submitContractVerification).toHaveBeenCalledWith(
        'HD-TEST',
        expect.objectContaining({
          documentSha256: 'a'.repeat(64),
          representativeName: 'Nguyễn Đại Diện',
          signedPdfBase64: expect.any(String)
        })
      )
    );
    expect(await screen.findByText('Đang kiểm tra hợp đồng đã ký')).toBeInTheDocument();
    expect(
      screen.queryByRole('button', { name: 'Xác nhận hợp đồng hợp lệ' })
    ).not.toBeInTheDocument();
  });
});

it('permits submission after portal delivery without pretending the email was sent', async () => {
  api.getContractVerification.mockResolvedValue({
    result: {
      status: 'INVITED',
      email_status: 'PUBLISHED',
      portal_received_by_me: true,
      approved_representative_name: 'Portal recipient'
    }
  });
  render(<ContractVerificationPanel number="HD-PORTAL" user={{ role: 'CUSTOMER' }} />);
  expect(await screen.findByText('Portal recipient')).toBeInTheDocument();
  expect(screen.getByRole('button', { name: 'Gửi lại hợp đồng có chữ ký' })).toBeInTheDocument();
  expect(screen.queryByText('Hợp đồng đã gửi qua email')).not.toBeInTheDocument();
});

it('shows a failed receipt write and never unlocks submission locally', async () => {
  api.getContractVerification.mockResolvedValue({
    result: { status: 'INVITED', email_status: 'PUBLISHED', document_sha256: 'a'.repeat(64) }
  });
  api.getIssuedContract.mockRejectedValue(new Error('Không tải được hợp đồng'));
  render(<ContractVerificationPanel number="HD-PORTAL" user={{ role: 'CUSTOMER' }} />);
  fireEvent.click(await screen.findByRole('button', { name: 'Tải và xác nhận đã nhận qua cổng' }));
  expect(await screen.findByRole('alert')).toHaveTextContent('Không tải được hợp đồng');
  expect(api.acknowledgeContractReceipt).not.toHaveBeenCalled();
  expect(
    screen.queryByRole('button', { name: 'Gửi lại hợp đồng có chữ ký' })
  ).not.toBeInTheDocument();
});
