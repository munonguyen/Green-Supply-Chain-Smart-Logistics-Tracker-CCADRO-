import React from 'react';
import { render, screen, fireEvent, waitFor } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import { beforeEach, describe, it, expect, vi } from 'vitest';
import CarbonAuditHub from '../systems/operations/features/carbon/CarbonAuditHub';
import { api } from '../services/api';
vi.mock('../context/AuthContext', () => ({
  useAuth: () => ({ user: { username: 'admin', role: 'ADMIN' } })
}));
vi.mock('../services/api', () => ({
  api: {
    getEnergyOverview: vi.fn(),
    getListPage: vi.fn(),
    validateEnergyProfile: vi.fn(),
    getEnergyObservation: vi.fn(),
    reviewEnergyObservation: vi.fn()
  }
}));
const page = (rows) => ({
  result: rows,
  pagination: {
    page: 0,
    size: 20,
    totalElements: rows.length,
    totalPages: rows.length ? 1 : 0,
    hasNext: false
  }
});
const renderHub = () =>
  render(
    <MemoryRouter>
      <CarbonAuditHub />
    </MemoryRouter>
  );
describe('Carbon evidence and measured validation', () => {
  beforeEach(() => {
    vi.clearAllMocks();
    localStorage.setItem('ccadro_token', 'qa.jwt.token');
    api.getEnergyOverview.mockResolvedValue({
      result: {
        profileCount: 0,
        minimumValidationTrips: 30,
        observations: { approved: 0, awaiting_review: 0 },
        factorVersion: 'EPA_2025_TABLE_2_TTW_CO2',
        factorSource: 'https://www.epa.gov/'
      }
    });
    api.getListPage.mockImplementation(() => Promise.resolve(page([])));
  });
  it('does not fabricate trips, savings or ISO verification when measurements are absent', async () => {
    renderHub();
    expect(await screen.findByText('Chưa có mô hình xe được kiểm chứng')).toBeInTheDocument();
    expect(screen.queryByText('TRIP-SH001')).not.toBeInTheDocument();
    expect(screen.queryByText(/ISO 14083:2023 Verified/)).not.toBeInTheDocument();
    expect(screen.queryByText(/Đo Kiểm Live/)).not.toBeInTheDocument();
    expect(screen.getByText(/Mục tiêu sai số 1–10% cần dữ liệu thật/)).toBeInTheDocument();
  });
  it('shows source failure rather than a made-up emissions total', async () => {
    api.getEnergyOverview.mockRejectedValue(new Error('Carbon source unavailable'));
    renderHub();
    expect(await screen.findByRole('alert')).toHaveTextContent('Carbon source unavailable');
    expect(screen.queryByText(/kgCO₂e.*giảm/)).not.toBeInTheDocument();
  });
  it('requires independent field samples before reporting target error', async () => {
    api.getListPage.mockImplementation((resource) =>
      Promise.resolve(
        page(
          resource === 'energyProfiles'
            ? [
                {
                  id: 'p1',
                  vehicle_id: 'v1',
                  vehicle_code: 'V1',
                  plate_number: 'QA',
                  revision: 0,
                  parameters: {},
                  validation: { status: 'NOT_VALIDATED' }
                }
              ]
            : []
        )
      )
    );
    api.validateEnergyProfile.mockResolvedValue({
      result: { report: { status: 'INSUFFICIENT_DATA', trainingTrips: 0, validationTrips: 0 } }
    });
    renderHub();
    fireEvent.click(await screen.findByRole('button', { name: 'Kiểm chứng hồ sơ đang chọn' }));
    await waitFor(() => expect(api.validateEnergyProfile).toHaveBeenCalledWith('p1'));
    expect(await screen.findByText('Chưa đủ mẫu độc lập')).toBeInTheDocument();
    expect(screen.queryByText('99% chính xác')).not.toBeInTheDocument();
  });
  it('keeps unreviewed reported fuel separate from approved CO2', async () => {
    api.getListPage.mockImplementation((resource) =>
      Promise.resolve(
        page(
          resource === 'energyObservations'
            ? [
                {
                  id: 'o1',
                  trip_code: 'QA-TRIP',
                  method: 'CAN_CONSUMED_COUNTER',
                  actual_main_liters: 25,
                  ttwMainCo2Kg: null,
                  status: 'SUBMITTED',
                  submitted_by: 'admin',
                  profile_frozen_before_trip: true,
                  feature_quality: 'READY_FOR_RETROSPECTIVE_VALIDATION'
                }
              ]
            : []
        )
      )
    );
    renderHub();
    fireEvent.click(screen.getByRole('button', { name: 'Phép đo theo chuyến' }));
    expect(await screen.findByText('QA-TRIP')).toBeInTheDocument();
    expect(screen.getByText('25 lít')).toBeInTheDocument();
    expect(screen.queryByRole('button', { name: 'Xem bằng chứng' })).not.toBeInTheDocument();
  });
  it('keeps fuel-purchase and consumed-fuel meanings visible', async () => {
    renderHub();
    expect(await screen.findByText(/Hóa đơn đổ dầu cho biết lượng mua/)).toBeInTheDocument();
    fireEvent.click(screen.getByRole('button', { name: 'Kịch bản tiêu thụ' }));
    expect(screen.getByText(/Kịch bản tính toán không ghi thành dữ liệu đo/)).toBeInTheDocument();
  });
});
