import React from 'react';
import { it, expect, vi } from 'vitest';
import { fireEvent, render, screen } from '@testing-library/react';
import WorkflowMonitorPanel from '../systems/admin/shared/WorkflowMonitorPanel';
import { api } from '../services/api';
vi.mock('../services/api', () => ({
  api: { getWorkflowMonitor: vi.fn(), getPaymentGatewayStatus: vi.fn() }
}));
it('shows a real reconciliation warning and separates configuration from proof of production readiness', async () => {
  api.getWorkflowMonitor.mockResolvedValue({
    result: {
      observedAt: '2026-12-08T01:00:00Z',
      counts: [{ severity: 'CRITICAL', count: 1 }],
      stages: [],
      findings: [
        {
          category: 'PAYOS_AMOUNT_MISMATCH',
          reference: 'PAY-QA',
          severity: 'CRITICAL',
          status: 'PENDING',
          next_action: 'Đối soát khoản thu'
        }
      ],
      detailLimit: 100,
      reviewAlertHours: 24,
      deliveryAlertSeconds: 300,
      emailConfigured: false
    }
  });
  api.getPaymentGatewayStatus.mockResolvedValue({ result: { payosConfigured: false } });
  render(<WorkflowMonitorPanel />);
  fireEvent.click(screen.getByRole('button', { name: 'Cập nhật giám sát' }));
  expect(await screen.findByText('PAY-QA')).toBeInTheDocument();
  expect(screen.getByText('Đối soát khoản thu')).toBeInTheDocument();
  expect(screen.getByText('PayOS chưa đủ cấu hình thu tiền thật.')).toBeInTheDocument();
  expect(screen.getByText(/Xác thực chứng thư số tự động chưa được tích hợp/)).toBeInTheDocument();
});
