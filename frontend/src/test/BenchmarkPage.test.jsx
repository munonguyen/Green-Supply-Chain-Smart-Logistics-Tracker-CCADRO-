import React from 'react';
import { render, screen } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import { describe, it, expect, vi, beforeEach } from 'vitest';
import BenchmarkPage from '../systems/operations/features/carbon/BenchmarkPage';
import { api } from '../services/api';
vi.mock('../services/api', () => ({ api: { getListPage: vi.fn() } }));
const renderPage = () =>
  render(
    <MemoryRouter>
      <BenchmarkPage />
    </MemoryRouter>
  );
describe('Carbon reference evidence', () => {
  beforeEach(() => {
    vi.clearAllMocks();
    localStorage.setItem('ccadro_token', 'qa.jwt.token');
    api.getListPage.mockResolvedValue({
      result: [],
      pagination: { page: 0, size: 20, totalElements: 0, totalPages: 0 }
    });
  });
  it('never fabricates corridors, avoided emissions or certifications for an empty source', async () => {
    renderPage();
    expect(await screen.findByText('Chưa có dữ liệu đối chuẩn phù hợp.')).toBeInTheDocument();
    expect(screen.queryByText('ISO 14083 Audited')).not.toBeInTheDocument();
    expect(screen.queryByText(/142.8/)).not.toBeInTheDocument();
  });
  it('renders server reference records with their comparability limitation', async () => {
    api.getListPage.mockResolvedValue({
      result: [
        {
          id: 'qa',
          benchmarkName: 'QA source corridor',
          originZone: 'A',
          destinationZone: 'B',
          periodMonth: '2026-10',
          averageCo2ePerTonneKm: 0.082,
          bestInClassCo2ePerTonneKm: 0.068
        }
      ],
      pagination: { page: 0, size: 20, totalElements: 1, totalPages: 1 }
    });
    renderPage();
    expect(await screen.findByText('QA source corridor')).toBeInTheDocument();
    expect(screen.getByText('Chưa đủ căn cứ xác nhận tính tương đồng')).toBeInTheDocument();
  });
  it('shows a source error without fallback demo records', async () => {
    api.getListPage.mockRejectedValue(new Error('Reference source unavailable'));
    renderPage();
    expect(await screen.findByRole('alert')).toHaveTextContent('Reference source unavailable');
    expect(screen.queryByText('QA source corridor')).not.toBeInTheDocument();
  });
});
