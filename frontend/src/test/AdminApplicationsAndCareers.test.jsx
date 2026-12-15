import React from 'react';
import { fireEvent, render, screen, waitFor, within } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { AuthProvider, useAuth } from '../context/AuthContext';
import { ThemeProvider } from '../context/ThemeContext';
import { api } from '../services/api';
import CareersApplyPage from '../systems/public/features/careers/CareersApplyPage';
import GovernanceAndSafetyPage from '../systems/admin/features/governance/GovernanceAndSafetyPage';

function AdminApplicationsHarness() {
  const { user, login } = useAuth();
  return (
    <div>
      <button type="button" data-testid="btn-login-admin" onClick={() => login('admin', '123')}>
        Login Admin
      </button>
      <div data-testid="active-admin">{user ? user.username : 'ANON'}</div>
      <GovernanceAndSafetyPage defaultTab="RBAC" defaultRbacSubTab="APPLICATIONS" />
    </div>
  );
}

describe('Public Careers Portal & Admin Job Application Onboarding', () => {
  beforeEach(() => {
    vi.stubEnv('VITE_DEMO_MODE', 'true');
    vi.spyOn(globalThis, 'fetch').mockRejectedValue(new Error('Offline test harness'));
    const store = new Map();
    Object.defineProperty(window, 'localStorage', {
      configurable: true,
      value: {
        getItem: (k) => (store.has(k) ? store.get(k) : null),
        setItem: (k, v) => store.set(k, String(v)),
        removeItem: (k) => store.delete(k),
        clear: () => store.clear()
      }
    });
  });

  afterEach(() => {
    vi.restoreAllMocks();
    vi.unstubAllEnvs();
  });

  it('allows public candidate to apply as Driver and look up progress by applicationCode and PIN', async () => {
    const submission = vi.spyOn(api, 'submitPublicApplication');
    render(
      <MemoryRouter>
        <CareersApplyPage />
      </MemoryRouter>
    );

    expect(
      screen.getByRole('heading', { level: 1, name: /Cùng xây dựng những hành trình xanh/i })
    ).toBeInTheDocument();

    fireEvent.change(screen.getByPlaceholderText('VD: Đỗ Văn Khải'), {
      target: { value: 'Nguyễn Hoàng Nam' }
    });
    fireEvent.change(screen.getByPlaceholderText('khai.driver@gmail.com'), {
      target: { value: 'nam.driver@gmail.com' }
    });
    fireEvent.change(screen.getByPlaceholderText('0912-345-678'), {
      target: { value: '0909-888-777' }
    });
    fireEvent.change(screen.getByPlaceholderText('079092004512'), {
      target: { value: '079192004512' }
    });
    fireEvent.change(screen.getByLabelText(/Kinh nghiệm thực tế & ghi chú ứng tuyển/), {
      target: { value: 'Kinh nghiệm vận tải cần lưu vào hồ sơ.' }
    });
    fireEvent.change(screen.getByPlaceholderText('790192004512'), {
      target: { value: '790195009999' }
    });

    fireEvent.change(screen.getByLabelText(/Ngày sinh/), { target: { value: '1990-01-01' } });
    fireEvent.change(screen.getByLabelText(/Ngày cấp GPLX/), { target: { value: '2025-01-01' } });
    fireEvent.change(screen.getByLabelText(/Hạn GPLX/), { target: { value: '2030-01-01' } });
    fireEvent.click(screen.getByRole('button', { name: /Gửi Hồ Sơ Ứng Tuyển/i }));

    const appCodeEl = await screen.findByTestId('receipt-app-code');
    const pinEl = screen.getByTestId('receipt-lookup-pin');
    const createdCode = appCodeEl.textContent;
    const createdPin = pinEl.textContent;

    expect(submission).toHaveBeenCalledWith(
      expect.objectContaining({
        appliedRoleCode: 'DRIVER',
        nationalId: '079192004512',
        dateOfBirth: '1990-01-01',
        resumeSummary: 'Kinh nghiệm vận tải cần lưu vào hồ sơ.'
      })
    );
    expect(createdCode).toMatch(/^APP-2026-/);
    expect(createdPin).toMatch(/^\d{6}$/);

    fireEvent.click(screen.getByRole('button', { name: /Tra cứu tiến độ hồ sơ ngay/i }));
    fireEvent.click(screen.getByRole('button', { name: /Kiểm Tra/i }));

    expect(
      await screen.findByText(new RegExp(`Nguyễn Hoàng Nam — ${createdCode}`))
    ).toBeInTheDocument();
    expect(screen.getByText('Đã Nộp Hồ Sơ')).toBeInTheDocument();
  });

  it('renders the actual API title and public branches without invented salary or badges', async () => {
    vi.spyOn(api, 'getCareerOpenings').mockResolvedValue({
      result: [
        {
          roleCode: 'DRIVER',
          roleTitle: 'Tài xế vận tải từ API',
          category: 'DRIVER_FLEET',
          requirementsSummary: 'Giấy phép còn hiệu lực',
          activeBranches: [
            { id: 'real-branch', branchCode: 'DN-01', branchName: 'Chi nhánh Đồng Nai' }
          ]
        }
      ]
    });
    const privateBranches = vi.spyOn(api, 'getBranches');
    render(
      <MemoryRouter>
        <CareersApplyPage />
      </MemoryRouter>
    );
    expect(
      await screen.findByRole('button', { name: 'Ứng tuyển: Tài xế vận tải từ API' })
    ).toHaveAttribute('aria-pressed', 'true');
    expect(screen.getByLabelText('Chi nhánh mong muốn làm việc')).toHaveValue('DN-01');
    expect(screen.getByLabelText(/Ngày sinh/)).toBeRequired();
    expect(screen.getByRole('option', { name: 'Chi nhánh Đồng Nai (DN-01)' })).toBeInTheDocument();
    expect(screen.queryByText(/28.000.000/)).not.toBeInTheDocument();
    expect(screen.queryByText(/Role nghiệp vụ|Zero-Trust/)).not.toBeInTheDocument();
    expect(privateBranches).not.toHaveBeenCalled();
  });

  it('selects an available server role and shows its relevant fields', async () => {
    vi.spyOn(api, 'getCareerOpenings').mockResolvedValue({
      result: [
        {
          roleCode: 'SAFETY_MANAGER',
          roleTitle: 'Chuyên viên an toàn từ API',
          category: 'CONTROL_AUDIT',
          requirementsSummary: 'Có chứng chỉ HSE',
          activeBranches: []
        }
      ]
    });
    render(
      <MemoryRouter>
        <CareersApplyPage />
      </MemoryRouter>
    );
    const opening = await screen.findByRole('button', {
      name: 'Ứng tuyển: Chuyên viên an toàn từ API'
    });
    await waitFor(() => expect(opening).toHaveAttribute('aria-pressed', 'true'));
    expect(screen.getByLabelText(/Mã chứng chỉ hành nghề/)).toBeInTheDocument();
    expect(screen.queryByLabelText(/Số Giấy phép lái xe/)).not.toBeInTheDocument();
    expect(screen.getByLabelText('Chi nhánh mong muốn làm việc')).toHaveValue('');
  });

  it('shows a genuine empty catalog and supports keyboard switching to lookup', async () => {
    vi.spyOn(api, 'getCareerOpenings').mockResolvedValue({ result: [] });
    render(
      <MemoryRouter>
        <CareersApplyPage />
      </MemoryRouter>
    );
    expect(await screen.findByText(/Hiện chưa có vị trí đang mở/)).toBeInTheDocument();
    expect(screen.getByRole('button', { name: /Gửi Hồ Sơ Ứng Tuyển/ })).toBeDisabled();
    const apply = screen.getByRole('tab', { name: /Nộp hồ sơ/ });
    apply.focus();
    fireEvent.keyDown(apply, { key: 'ArrowRight' });
    const lookup = screen.getByRole('tab', { name: 'Tra cứu hồ sơ' });
    expect(lookup).toHaveAttribute('aria-selected', 'true');
    expect(lookup).toHaveFocus();
    expect(screen.getByRole('tabpanel', { name: 'Tra cứu hồ sơ' })).toBeInTheDocument();
    expect(screen.getByLabelText('Mã hồ sơ')).toBeRequired();
  });

  it('renders the role and progress from the live public status DTO', async () => {
    vi.spyOn(api, 'getCareerOpenings').mockResolvedValue({
      result: [
        {
          roleCode: 'DRIVER',
          roleTitle: 'Tài xế từ danh mục công khai',
          category: 'DRIVER_FLEET',
          requirementsSummary: 'Giấy phép còn hiệu lực',
          activeBranches: []
        }
      ]
    });
    vi.spyOn(api, 'lookupCareerStatus').mockResolvedValue({
      result: {
        applicationCode: 'APP-2026-9999',
        fullName: 'Ứng viên kiểm tra',
        appliedRoleCode: 'DRIVER',
        applicationStatus: 'SCREENING',
        preferredBranchCode: 'DN-01'
      }
    });
    render(
      <MemoryRouter>
        <CareersApplyPage />
      </MemoryRouter>
    );
    await screen.findByRole('button', { name: 'Ứng tuyển: Tài xế từ danh mục công khai' });
    fireEvent.click(screen.getByRole('tab', { name: 'Tra cứu hồ sơ' }));
    fireEvent.change(screen.getByLabelText('Mã hồ sơ'), { target: { value: 'APP-2026-9999' } });
    fireEvent.change(screen.getByLabelText('Email hoặc mã PIN'), { target: { value: '123456' } });
    fireEvent.click(screen.getByRole('button', { name: /Kiểm Tra/ }));
    expect(await screen.findByText('Ứng viên kiểm tra — APP-2026-9999')).toBeInTheDocument();
    expect(screen.getByText('Tài xế từ danh mục công khai')).toBeInTheDocument();
    expect(screen.getByText('Sơ loại hồ sơ').closest('li')).toHaveAttribute('aria-current', 'step');
  });

  it('enforces drive test gate, approves & onboards Driver into Nhân Viên Lái Xe list', async () => {
    render(
      <MemoryRouter>
        <ThemeProvider>
          <AuthProvider>
            <AdminApplicationsHarness />
          </AuthProvider>
        </ThemeProvider>
      </MemoryRouter>
    );

    fireEvent.click(screen.getByTestId('btn-login-admin'));
    await waitFor(() => {
      expect(screen.getByTestId('active-admin')).toHaveTextContent('admin');
    });

    expect(await screen.findByText('APP-2026-0001')).toBeInTheDocument();
    expect(screen.getByText('Đỗ Văn Khải')).toBeInTheDocument();
    expect(screen.getByText('Lê Minh Tú')).toBeInTheDocument();

    const approveButtons = screen.getAllByRole('button', { name: /Xác Nhận Tiếp Nhận/i });

    // A candidate still in the interview stage cannot be accepted yet.
    expect(approveButtons[1]).toBeDisabled();
    const candidateRow = screen.getByText('APP-2026-0002').closest('tr');
    fireEvent.click(within(candidateRow).getByRole('button', { name: /Đánh Giá Vòng/i }));
    fireEvent.change(screen.getByLabelText('Chuyển trạng thái hồ sơ'), { target: { value: 'COMPLIANCE_CHECKING' } });
    fireEvent.click(screen.getByRole('button', { name: 'Lưu Đánh Giá' }));
    await waitFor(() => expect(screen.queryByRole('dialog')).not.toBeInTheDocument());

    // Even in compliance, a failed drive test blocks onboarding.
    fireEvent.click(screen.getAllByRole('button', { name: /Xác Nhận Tiếp Nhận/i })[1]);
    fireEvent.click(screen.getByRole('button', { name: /Xác Nhận Tiếp Nhận & Cấp TK/i }));

    expect(await screen.findByText(/phải hoàn thành kiểm tra tay lái/i)).toBeInTheDocument();

    // The modal isolates the background; finish the failed request and dismiss it first.
    await waitFor(() =>
      expect(
        screen.getByRole('button', { name: /Xác Nhận Tiếp Nhận & Cấp TK/i })
      ).not.toBeDisabled()
    );
    fireEvent.click(screen.getByRole('button', { name: 'Hủy' }));

    // Approve & Onboard APP-2026-0001 (Đỗ Văn Khải, driveTestPassed = true + full compliance)
    fireEvent.click(screen.getAllByRole('button', { name: /Xác Nhận Tiếp Nhận/i })[0]);
    fireEvent.click(screen.getByRole('button', { name: /Xác Nhận Tiếp Nhận & Cấp TK/i }));

    expect(await screen.findByText(/Đã tiếp nhận Đỗ Văn Khải/i)).toBeInTheDocument();

    // Verify new Driver appears in Nhân Viên Lái Xe tab
    fireEvent.click(screen.getByRole('button', { name: /Nhân Viên Lái Xe/i }));
    expect(await screen.findByText('Đỗ Văn Khải')).toBeInTheDocument();
  });
});
