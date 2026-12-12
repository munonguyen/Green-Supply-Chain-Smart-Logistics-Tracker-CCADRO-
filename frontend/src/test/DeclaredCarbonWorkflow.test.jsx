import React from 'react';
import { render, screen, fireEvent, waitFor } from '@testing-library/react';
import { beforeEach, afterEach, it, expect, vi } from 'vitest';
import DriverTripWorkflow from '../shared/components/DriverTripWorkflow';
import MonthlyCarbonReport from '../systems/operations/features/carbon/MonthlyCarbonReport';
import { api } from '../services/api';
const trip = { id: 'trip-1', shipmentId: 'ship-1', tripCode: 'SYNTHETIC', status: 'DELIVERED' };
const ok = (result) => ({ result });
beforeEach(() => {
  vi.spyOn(api, 'getTrips').mockResolvedValue(ok([trip]));
  vi.spyOn(api, 'getTrip').mockResolvedValue(ok(trip));
});
afterEach(() => vi.restoreAllMocks());
async function fill() {
  await screen.findByRole('button', { name: 'Kết thúc cả chuyến và tính CO₂' });
  for (const [label, value] of [
    ['Tổng km toàn chu kỳ', '120'],
    ['Km rỗng trong tổng km', '20'],
    ['Nhiên liệu đã tiêu thụ (lít)', '100'],
    ['Căn cứ lượng tiêu thụ', 'Cân bằng bồn toàn chuyến']
  ]) {
    fireEvent.change(screen.getByLabelText(label), { target: { value } });
  }
}
it('closes the whole trip then submits only declared fuel, without fake GPS or payload defaults', async () => {
  const complete = vi
    .spyOn(api, 'completeTrip')
    .mockResolvedValue(
      ok({ ...trip, status: 'COMPLETED', declaredDistanceKm: 120, emptyRunningDistanceKm: 20 })
    );
  const calculate = vi.spyOn(api, 'calculateTripCarbon').mockResolvedValue(
    ok({
      calculationStatus: 'CALCULATED',
      ttwCo2Kg: 269.7197,
      factorVersion: 'EPA_TEST',
      factorSource: 'https://example.invalid/factor'
    })
  );
  render(<DriverTripWorkflow />);
  await fill();
  fireEvent.click(screen.getByRole('button', { name: 'Kết thúc cả chuyến và tính CO₂' }));
  await screen.findByText(/Ước tính CO₂ từ nhiên liệu khai báo:/);
  expect(complete).toHaveBeenCalledWith('trip-1', {
    totalDistanceKm: 120,
    emptyRunningDistanceKm: 20
  });
  expect(calculate).toHaveBeenCalledWith({
    tripId: 'trip-1',
    calculationType: 'POST_TRIP_ACCOUNTING',
    fuelConsumedLiters: 100,
    fuelEvidenceReference: 'Cân bằng bồn toàn chuyến'
  });
});
it('retries fuel alone after completion succeeded but carbon failed', async () => {
  const complete = vi
    .spyOn(api, 'completeTrip')
    .mockResolvedValue(
      ok({ ...trip, status: 'COMPLETED', declaredDistanceKm: 120, emptyRunningDistanceKm: 20 })
    );
  const calculate = vi
    .spyOn(api, 'calculateTripCarbon')
    .mockRejectedValueOnce(new Error('Carbon unavailable'))
    .mockResolvedValue(ok({ calculationStatus: 'CALCULATED', ttwCo2Kg: 269.7197 }));
  render(<DriverTripWorkflow />);
  await fill();
  fireEvent.click(screen.getByRole('button', { name: 'Kết thúc cả chuyến và tính CO₂' }));
  expect(await screen.findByRole('alert')).toHaveTextContent('Carbon unavailable');
  expect(screen.queryByText(/Ước tính CO₂ từ nhiên liệu khai báo:/)).not.toBeInTheDocument();
  fireEvent.click(screen.getByRole('button', { name: 'Lưu lại nhiên liệu và tính CO₂' }));
  await screen.findByText(/Ước tính CO₂ từ nhiên liệu khai báo:/);
  expect(complete).toHaveBeenCalledTimes(1);
  expect(calculate).toHaveBeenCalledTimes(2);
});
it('POD confirms delivery without pretending it completed the trip or calculated carbon', async () => {
  api.getTrip
    .mockResolvedValueOnce(ok({ ...trip, status: 'EN_ROUTE' }))
    .mockResolvedValue(ok(trip));
  const pod = vi.spyOn(api, 'submitCarbonPod').mockResolvedValue(ok({ id: 'pod-1' }));
  const complete = vi.spyOn(api, 'completeTrip'),
    calculate = vi.spyOn(api, 'calculateTripCarbon');
  render(<DriverTripWorkflow />);
  fireEvent.change(await screen.findByLabelText('Người nhận'), {
    target: { value: 'Người nhận thật' }
  });
  fireEvent.click(screen.getByRole('button', { name: 'Xác nhận giao hàng' }));
  await screen.findByRole('button', { name: 'Kết thúc cả chuyến và tính CO₂' });
  expect(pod).toHaveBeenCalledWith({
    tripId: 'trip-1',
    shipmentId: 'ship-1',
    recipientName: 'Người nhận thật'
  });
  expect(complete).not.toHaveBeenCalled();
  expect(calculate).not.toHaveBeenCalled();
});
it('does not render a zero total when monthly reporting fails', async () => {
  vi.spyOn(api, 'getCarbonSummary').mockRejectedValue(new Error('Report unavailable'));
  render(<MonthlyCarbonReport />);
  expect(await screen.findByRole('alert')).toHaveTextContent('Report unavailable');
  expect(screen.queryByText(/0 kg/)).not.toBeInTheDocument();
});
it('distinguishes an empty month from a zero-emission fleet', async () => {
  vi.spyOn(api, 'getCarbonSummary').mockResolvedValue(
    ok({ tripCount: 0, totalCo2Kg: 0, rows: [] })
  );
  render(<MonthlyCarbonReport />);
  await waitFor(() =>
    expect(screen.getByText('Chưa có kết quả nhiên liệu hợp lệ trong tháng')).toBeInTheDocument()
  );
  expect(screen.queryByText(/0 kg/)).not.toBeInTheDocument();
});

it('customer report uses its server-scoped endpoint rather than the fleet aggregate', async () => {
  const fleet = vi.spyOn(api, 'getCarbonSummary');
  const own = vi
    .spyOn(api, 'getOwnCarbonSummary')
    .mockResolvedValue(ok({ tripCount: 0, rows: [] }));
  render(<MonthlyCarbonReport own />);
  await screen.findByText('Chưa có kết quả nhiên liệu hợp lệ trong tháng');
  expect(own).toHaveBeenCalled();
  expect(fleet).not.toHaveBeenCalled();
});

it('loads the current saved fuel result after reopening a completed trip', async () => {
  api.getTrip.mockResolvedValue(ok({ ...trip, status: 'COMPLETED', declaredDistanceKm: 60, emptyRunningDistanceKm: 30 }));
  vi.spyOn(api, 'getTripCarbon').mockResolvedValue(ok([
    { calculationType: 'POST_TRIP_ACCOUNTING', versionNumber: 1, calculationStatus: 'SUPERSEDED', ttwCo2Kg: 53.9439 },
    { calculationType: 'POST_TRIP_ACCOUNTING', versionNumber: 2, calculationStatus: 'CALCULATED', ttwCo2Kg: 48.5495, fuelConsumedLiters: 18, fuelEvidenceReference: 'Căn cứ đã lưu cả chu kỳ' }
  ]));
  render(<DriverTripWorkflow />);
  expect(await screen.findByText('48,55 kg CO₂ TTW')).toBeInTheDocument();
  expect(screen.getByLabelText('Nhiên liệu đã tiêu thụ (lít)')).toHaveValue(18);
  expect(screen.getByLabelText('Căn cứ lượng tiêu thụ')).toHaveValue('Căn cứ đã lưu cả chu kỳ');
  expect(screen.queryByText('53,944 kg CO₂ TTW')).not.toBeInTheDocument();
});
it('does not revive a superseded carbon value when the newest result is blocked', async () => {
  api.getTrip.mockResolvedValue(ok({ ...trip, status: 'COMPLETED' }));
  vi.spyOn(api, 'getTripCarbon').mockResolvedValue(ok([
    { calculationType: 'POST_TRIP_ACCOUNTING', versionNumber: 1, calculationStatus: 'SUPERSEDED', ttwCo2Kg: 53.9439 },
    { calculationType: 'POST_TRIP_ACCOUNTING', versionNumber: 2, calculationStatus: 'BLOCKED' }
  ]));
  render(<DriverTripWorkflow />);
  await screen.findByText(/Kết quả hiện hành chưa tính được/);
  expect(screen.queryByText('53,944 kg CO₂ TTW')).not.toBeInTheDocument();
});
