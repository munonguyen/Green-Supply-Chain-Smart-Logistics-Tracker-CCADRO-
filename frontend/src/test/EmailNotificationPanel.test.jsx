import React from 'react';
import { beforeEach, it, expect, vi } from 'vitest';
import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import EmailNotificationPanel from '../systems/admin/shared/EmailNotificationPanel';
import { api } from '../services/api';
vi.mock('../services/api', () => ({
  api: { getBusinessEmailJobs: vi.fn(), retryBusinessEmail: vi.fn() }
}));
beforeEach(() => vi.clearAllMocks());

it('shows the actual missing sender configuration', async () => {
  api.getBusinessEmailJobs.mockResolvedValue({
    result: {
      provider: {
        configured: false,
        missingConfiguration: ['CCADRO_BREVO_API_KEY', 'CCADRO_EMAIL_SENDER']
      },
      portalConfigured: false,
      jobs: [],
      outbox: []
    }
  });
  render(<EmailNotificationPanel />);
  fireEvent.click(screen.getByText('Thông báo email doanh nghiệp'));
  fireEvent.click(screen.getByRole('button', { name: 'Cập nhật trạng thái email' }));
  expect(await screen.findByText('Email đang chờ cấu hình gửi thật.')).toBeInTheDocument();
  expect(screen.getByText(/CCADRO_BREVO_API_KEY/)).toBeInTheDocument();
});

it('queues a retry only after the operator records provider review', async () => {
  api.getBusinessEmailJobs.mockResolvedValue({
    result: {
      provider: { configured: true },
      portalConfigured: true,
      outbox: [],
      jobs: [
        {
          id: 'qa-email',
          event_type: 'CONTRACT_APPROVED',
          aggregate_reference: 'HD-QA',
          recipient_email: 'qa@example.invalid',
          status: 'REVIEW_REQUIRED',
          attempts: 1
        }
      ]
    }
  });
  api.retryBusinessEmail.mockResolvedValue({ result: 'queued' });
  render(<EmailNotificationPanel />);
  fireEvent.click(screen.getByText('Thông báo email doanh nghiệp'));
  fireEvent.click(screen.getByRole('button', { name: 'Cập nhật trạng thái email' }));
  fireEvent.click(await screen.findByRole('button', { name: 'Đối soát và gửi lại' }));
  expect(screen.getByRole('button', { name: 'Xếp hàng gửi lại' })).toBeDisabled();
  fireEvent.click(screen.getByRole('checkbox'));
  fireEvent.change(screen.getByLabelText('Biên bản / tham chiếu đối soát'), {
    target: { value: 'QA-PROVIDER-LOG' }
  });
  fireEvent.click(screen.getByRole('button', { name: 'Xếp hàng gửi lại' }));
  await waitFor(() =>
    expect(api.retryBusinessEmail).toHaveBeenCalledWith('qa-email', {
      providerChecked: true,
      evidenceReference: 'QA-PROVIDER-LOG'
    })
  );
});

it('routes a reviewed contract PDF retry to the correct email queue', async () => {
  api.getBusinessEmailJobs.mockResolvedValue({
    result: {
      provider: { configured: true },
      portalConfigured: true,
      outbox: [],
      jobs: [
        {
          id: 'qa-contract',
          kind: 'CONTRACT',
          event_type: 'CONTRACT_INVITATION',
          aggregate_reference: 'HD-QA',
          recipient_email: 'qa@example.invalid',
          status: 'REVIEW_REQUIRED',
          attempts: 1
        }
      ]
    }
  });
  api.retryBusinessEmail.mockResolvedValue({ result: 'queued' });
  render(<EmailNotificationPanel />);
  fireEvent.click(screen.getByRole('button', { name: 'Cập nhật trạng thái email' }));
  fireEvent.click(await screen.findByRole('button', { name: 'Đối soát và gửi lại' }));
  fireEvent.click(screen.getByRole('checkbox'));
  fireEvent.change(screen.getByLabelText('Biên bản / tham chiếu đối soát'), {
    target: { value: 'QA-CONTRACT-PROVIDER-REVIEW' }
  });
  fireEvent.click(screen.getByRole('button', { name: 'Xếp hàng gửi lại' }));
  await waitFor(() =>
    expect(api.retryBusinessEmail).toHaveBeenCalledWith('qa-contract', {
      providerChecked: true,
      evidenceReference: 'QA-CONTRACT-PROVIDER-REVIEW',
      kind: 'CONTRACT'
    })
  );
});
