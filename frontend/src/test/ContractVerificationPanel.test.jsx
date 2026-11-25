import React from 'react';
import { describe, expect, it, vi, beforeEach } from 'vitest';
import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import ContractVerificationPanel from '../systems/customer/shared/ContractVerificationPanel';
import { api } from '../services/api';

vi.mock('../services/api', () => ({
  api: {
    getContractVerification: vi.fn(),
    submitContractVerification: vi.fn()
  }
}));
beforeEach(() => vi.clearAllMocks());

it('waits for the invitation email to be sent before showing submission fields', async () => {
  api.getContractVerification.mockResolvedValue({ result: { status: 'INVITED', email_status: 'PUBLISHED' } });
  render(<ContractVerificationPanel number="HD-TEST" user={{ role: 'CUSTOMER' }}/>);
  expect(await screen.findByText('Đã xếp hàng gửi hợp đồng')).toBeInTheDocument();
  expect(screen.queryByLabelText(/Họ tên người ký/)).not.toBeInTheDocument();
});

describe('company contract submission', () => {
  it('uploads both documents with the issued digest and keeps the contract pending review', async () => {
    api.getContractVerification
      .mockResolvedValueOnce({ result: { status: 'INVITED', email_status: 'SENT', document_sha256: 'a'.repeat(64) } })
      .mockResolvedValue({ result: { status: 'PENDING_REVIEW' } });
    api.submitContractVerification.mockResolvedValue({ result: { status: 'PENDING_REVIEW' } });
    render(<ContractVerificationPanel number="HD-TEST" user={{ role: 'CUSTOMER' }}/>);
    fireEvent.change(await screen.findByLabelText(/Họ tên người ký/), { target: { value: 'Nguyễn Đại Diện' } });
    fireEvent.change(screen.getByLabelText(/Căn cứ đại diện/), { target: { value: 'Ủy quyền 123' } });
    const file = new File(['%PDF-1.7 test'], 'contract.pdf', { type: 'application/pdf' });
    fireEvent.change(screen.getByLabelText(/Hợp đồng đã ký/), { target: { files: [file] } });
    fireEvent.change(screen.getByLabelText(/Hồ sơ đại diện, ủy quyền/), { target: { files: [file] } });
    fireEvent.submit(screen.getByRole('button', { name: 'Nộp hồ sơ thẩm định' }).closest('form'));
    await waitFor(() => expect(api.submitContractVerification).toHaveBeenCalledWith('HD-TEST', expect.objectContaining({
      documentSha256: 'a'.repeat(64), representativeName: 'Nguyễn Đại Diện',
      signedPdfBase64: expect.any(String), authorityPdfBase64: expect.any(String)
    })));
    expect(await screen.findByText('Đang thẩm định hồ sơ')).toBeInTheDocument();
    expect(screen.queryByRole('button', { name: 'Duyệt sau thẩm định' })).not.toBeInTheDocument();
  });
});
