import React from 'react';
import { render, screen, waitFor, fireEvent } from '@testing-library/react';
import { beforeEach, it, expect, vi } from 'vitest';
import TripLedgerPanel from '../systems/operations/features/carbon/TripLedgerPanel';
import { api } from '../services/api';
import { useAuth } from '../context/AuthContext';
vi.mock('../context/AuthContext', () => ({
  useAuth: vi.fn(() => ({ user: { role: 'ESG_AUDITOR' } }))
}));
vi.mock('../services/api', () => ({
  api: {
    submitTripOperations: vi.fn(),
    getTripLedger: vi.fn(),
    getLedgerEvidence: vi.fn(),
    publishTripLedger: vi.fn(),
    reviewLedgerEvidence: vi.fn()
  }
}));
beforeEach(() => {
  vi.clearAllMocks();
  useAuth.mockReturnValue({ user: { role: 'ESG_AUDITOR' } });
  api.getLedgerEvidence.mockResolvedValue({ result: [] });
});
it('preserves available TTW and does not show a fabricated WTW zero', async () => {
  api.getTripLedger.mockResolvedValue({
    result: {
      status: 'WTW_INCOMPLETE',
      version: 1,
      eligibleAmounts: { ttwCo2Kg: 250, ttwCo2eKg: 300, wttCo2eKg: null, wtwCo2eKg: null }
    }
  });
  render(<TripLedgerPanel tripId="trip" />);
  expect(await screen.findByText('WTW chưa đầy đủ')).toBeInTheDocument();
  expect(screen.getByText('250 kg CO₂')).toBeInTheDocument();
  expect(screen.getByText('300 kg CO₂e')).toBeInTheDocument();
  expect(screen.getAllByText('Chưa đủ dữ liệu')).toHaveLength(2);
  expect(screen.queryByText('0 kg CO₂e')).not.toBeInTheDocument();
});
it('withholds stale historical values from live indicators', async () => {
  api.getTripLedger.mockResolvedValue({
    result: {
      status: 'STALE_EVIDENCE',
      version: 1,
      eligibleAmounts: null,
      output: { amounts: { wtwCo2eKg: 400 }, emptyRunningDistanceKm: 20 },
      inputSnapshot: {}
    }
  });
  render(<TripLedgerPanel tripId="trip" />);
  expect(await screen.findByText(/Chứng từ đã thay đổi/)).toBeInTheDocument();
  expect(screen.getAllByText('Chưa đủ dữ liệu')).toHaveLength(4);
  expect(screen.queryByText('400 kg CO₂e')).not.toBeInTheDocument();
});
it('refreshes the current version after an independent review', async () => {
  api.getTripLedger.mockResolvedValue({ result: { status: 'BLOCKED' } });
  api.getLedgerEvidence.mockResolvedValue({
    result: [
      {
        id: 'factor1',
        kind: 'FACTOR',
        status: 'SUBMITTED',
        submitted_by: 'engineer',
        definition_json: '{"code":"TEST"}'
      }
    ]
  });
  api.reviewLedgerEvidence.mockResolvedValue({ result: { status: 'APPROVED' } });
  render(<TripLedgerPanel tripId="trip" />);
  const approve = await screen.findByRole('button', { name: 'Duyệt' });
  expect(approve).toBeDisabled();
  fireEvent.change(screen.getByLabelText('Căn cứ đối chiếu độc lập'), {
    target: { value: 'Reviewed source document and unit' }
  });
  fireEvent.click(approve);
  await waitFor(() =>
    expect(api.reviewLedgerEvidence).toHaveBeenCalledWith('factor1', {
      approve: true,
      evidenceReference: 'Reviewed source document and unit'
    })
  );
  expect(await screen.findByRole('status')).toHaveTextContent('Đã duyệt độc lập');
  expect(api.getTripLedger).toHaveBeenCalledTimes(2);
});

it('preserves second-precision meter boundaries when dispatch submits operation evidence', async () => {
  useAuth.mockReturnValue({ user: { role: 'DISPATCHER' } });
  api.getTripLedger.mockResolvedValue({ result: { status: 'BLOCKED' } });
  api.submitTripOperations.mockResolvedValue({ result: { status: 'SUBMITTED' } });
  render(<TripLedgerPanel tripId="trip" />);
  await screen.findByText('Chưa có sổ đã công bố');
  fireEvent.click(screen.getByText('Nộp chặng có tải, chạy rỗng và chờ'));
  fireEvent.change(screen.getByLabelText('Bắt đầu'), { target: { value: '2026-01-02T12:00:15' } });
  fireEvent.change(screen.getByLabelText('Kết thúc'), { target: { value: '2026-01-02T12:01:16' } });
  fireEvent.change(screen.getByLabelText('Quãng đường (km)'), { target: { value: '1' } });
  fireEvent.change(screen.getByLabelText('Tải thực tế (tấn)'), { target: { value: '10' } });
  fireEvent.change(screen.getByLabelText('Chứng từ chặng'), {
    target: { value: 'Weighbridge and GPS records' }
  });
  fireEvent.change(screen.getByLabelText('Căn cứ toàn bộ chu kỳ'), {
    target: { value: 'Reconciled single-shipment interval' }
  });
  fireEvent.click(screen.getByRole('checkbox'));
  fireEvent.click(screen.getByRole('button', { name: 'Nộp chứng từ chặng' }));
  await waitFor(() =>
    expect(api.submitTripOperations).toHaveBeenCalledWith(
      'trip',
      expect.objectContaining({
        from: new Date('2026-01-02T12:00:15').toISOString(),
        to: new Date('2026-01-02T12:01:16').toISOString(),
        legs: [expect.objectContaining({ distanceKm: 1, payloadTons: 10 })]
      })
    )
  );
  expect(await screen.findByRole('status')).toHaveTextContent('cần người khác duyệt');
});
