import React from 'react';
import { render, screen, waitFor } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import { it, expect, vi } from 'vitest';
import ShipperPortalPage from '../systems/hub/features/portal/ShipperPortalPage';
import { api } from '../services/api';
vi.mock('../context/AuthContext', async (importOriginal) => ({
  ...(await importOriginal()),
  useAuth: () => ({
    user: { username: 'hub-live', role: 'OPERATOR', assignedHubCode: 'HUB-DINHBANG-BN' },
    demoIdentity: false,
    accounts: [],
    hubAuthAuditLogs: [],
    logout: vi.fn()
  })
}));
vi.mock('../context/ThemeContext', () => ({
  useTheme: () => ({ isDark: false, toggleTheme: vi.fn() })
}));
vi.mock('../services/api', () => ({
  api: {
    getDistributionHubs: vi.fn(() => Promise.reject(new Error('offline'))),
    getShipperHandovers: vi.fn(() => Promise.reject(new Error('offline'))),
    getHubShipperWorkspacePage: vi.fn(() => Promise.reject(new Error('offline'))),
    getHubShipperStreamUrl: vi.fn(() => '/unused')
  }
}));
it('does not load demonstration manifests or assignments into a live disconnected hub', async () => {
  render(
    <MemoryRouter>
      <ShipperPortalPage />
    </MemoryRouter>
  );
  await waitFor(() => expect(api.getHubShipperWorkspacePage).toHaveBeenCalled());
  expect(screen.queryByTestId('manifest-item-WB-AMATA-8192-01')).not.toBeInTheDocument();
  expect(screen.queryByTestId('manifest-item-PKG-DB-0001')).not.toBeInTheDocument();
  expect(screen.queryByTestId('btn-ingest-manifest')).not.toBeInTheDocument();
});

it('loads the scoped OPERATOR workspace from the real data envelope without global asset reads', async () => {
  api.getDistributionHubs.mockClear();
  api.getShipperHandovers.mockClear();
  api.getHubShipperWorkspacePage.mockResolvedValueOnce({
    code: 1000,
    data: {
      pages: {},
      summary: {},
      workspace: {
        isolatedHubCode: 'HUB-DINHBANG-BN',
        hub: {
          hubCode: 'HUB-DINHBANG-BN',
          hubName: 'Hub kiểm thử phạm vi',
          centerLat: 21,
          centerLng: 105,
          coverageRadiusKm: 5,
          address: 'Địa chỉ thử',
          companyName: 'Doanh nghiệp thử'
        },
        manifestItems: [],
        hubShippers: [],
        incomingHandovers: []
      }
    }
  });
  render(
    <MemoryRouter>
      <ShipperPortalPage />
    </MemoryRouter>
  );
  await waitFor(() =>
    expect(screen.getAllByText('Hub kiểm thử phạm vi').length).toBeGreaterThan(0)
  );
  expect(api.getDistributionHubs).not.toHaveBeenCalled();
  expect(api.getShipperHandovers).not.toHaveBeenCalled();
});
