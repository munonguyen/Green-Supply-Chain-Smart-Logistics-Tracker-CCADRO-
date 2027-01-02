import React from 'react';
import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import PrivacyPolicyPage from '../systems/public/features/legal/PrivacyPolicyPage';
import TermsOfServicePage from '../systems/public/features/legal/TermsOfServicePage';
import AccountSettingsModal from '../shared/components/account/AccountSettingsModal';

const mockGetAccountOtpStatus = vi.fn();
const mockSendAccountOtp = vi.fn();
const mockVerifyAccountOtp = vi.fn();
const mockOpenEotpPopup = vi.fn();
const mockGetActiveSessions = vi.fn();

vi.mock('../context/AuthContext', () => ({
  getAccessibleWorkspaces: () => [],
  getDefaultPortalPath: () => '/customer',
  useAuth: () => ({
    user: {
      username: 'alice_b2b',
      fullName: 'Alice Nguyen',
      email: 'alice@logivern.online',
      phone: '0901234567',
      role: 'CUSTOMER'
    },
    changeOwnPassword: vi.fn(),
    updateOwnProfile: vi.fn(),
    logout: vi.fn(),
    demoIdentity: false
  })
}));

vi.mock('../context/ThemeContext', () => ({
  useTheme: () => ({
    isDark: false,
    toggleTheme: vi.fn()
  })
}));

vi.mock('../services/api', () => ({
  api: {
    getAccountOtpStatus: (...args) => mockGetAccountOtpStatus(...args),
    sendAccountOtp: (...args) => mockSendAccountOtp(...args),
    verifyAccountOtp: (...args) => mockVerifyAccountOtp(...args),
    getActiveSessions: (...args) => mockGetActiveSessions(...args)
  }
}));

vi.mock('../utils/eotpPopup', () => ({
  openEotpPopup: (...args) => mockOpenEotpPopup(...args),
  describeEotpPopupError: (reason) => `popup_error_${reason}`
}));

describe('Legal Policy Pages & Account OTP Verification', () => {
  beforeEach(() => {
    vi.clearAllMocks();
    mockGetAccountOtpStatus.mockResolvedValue({
      result: {
        emailVerified: false,
        phoneVerified: false
      }
    });
    mockGetActiveSessions.mockResolvedValue({ result: [] });
  });

  it('renders PrivacyPolicyPage and TermsOfServicePage', () => {
    const { unmount } = render(
      <MemoryRouter>
        <PrivacyPolicyPage />
      </MemoryRouter>
    );
    expect(screen.getByRole('heading', { name: /Chính Sách Bảo Mật/i })).toBeInTheDocument();
    expect(screen.getByText(/ViHAT eOTP/i)).toBeInTheDocument();
    unmount();

    render(
      <MemoryRouter>
        <TermsOfServicePage />
      </MemoryRouter>
    );
    expect(screen.getByRole('heading', { name: /Điều Khoản Dịch Vụ/i })).toBeInTheDocument();
    expect(screen.getByText(/support@logivern.online/i)).toBeInTheDocument();
  });

  it('sends and verifies Email OTP inside AccountSettingsModal', async () => {
    mockSendAccountOtp.mockResolvedValueOnce({
      result: {
        challengeId: 'acc-ch-1',
        maskedTarget: 'a***e@logivern.online',
        cooldownSeconds: 60,
        deliveryMode: 'SANDBOX',
        sandboxOtpCode: '246810'
      }
    });
    mockVerifyAccountOtp.mockResolvedValueOnce({
      result: {
        emailVerified: true,
        phoneVerified: false
      }
    });

    render(<AccountSettingsModal isOpen onClose={vi.fn()} initialTab="profile" />);
    await waitFor(() => {
      expect(mockGetAccountOtpStatus).toHaveBeenCalled();
    });

    fireEvent.click(screen.getByTestId('settings-send-email-otp'));
    await waitFor(() => {
      expect(mockSendAccountOtp).toHaveBeenCalledWith({
        channel: 'EMAIL',
        target: 'alice@logivern.online'
      });
    });

    fireEvent.change(screen.getByTestId('settings-otp-input'), { target: { value: '12' } });
    expect(screen.getByTestId('settings-verify-otp-btn')).toBeDisabled();

    fireEvent.change(screen.getByTestId('settings-otp-input'), { target: { value: '246810' } });
    fireEvent.click(screen.getByTestId('settings-verify-otp-btn'));
    await waitFor(() => {
      expect(mockVerifyAccountOtp).toHaveBeenCalledWith({
        challengeId: 'acc-ch-1',
        otpCode: '246810'
      });
    });
    expect(screen.getByText(/Đã xác minh thông tin liên hệ thành công/i)).toBeInTheDocument();
  });

  it('verifies Phone OTP via eOTP popup', async () => {
    mockSendAccountOtp.mockResolvedValueOnce({
      result: {
        challengeId: 'acc-pop-1',
        maskedTarget: '090****567',
        cooldownSeconds: 60,
        popupSession: 'eops_acc_1'
      }
    });
    mockOpenEotpPopup.mockResolvedValueOnce({ result: 'eopr_acc_ok' });
    mockVerifyAccountOtp.mockResolvedValueOnce({
      result: {
        emailVerified: false,
        phoneVerified: true
      }
    });

    render(<AccountSettingsModal isOpen onClose={vi.fn()} initialTab="profile" />);
    await waitFor(() => {
      expect(mockGetAccountOtpStatus).toHaveBeenCalled();
    });

    fireEvent.click(screen.getByTestId('settings-send-sms-otp'));
    await waitFor(() => {
      expect(mockVerifyAccountOtp).toHaveBeenCalledWith({
        challengeId: 'acc-pop-1',
        popupResult: 'eopr_acc_ok'
      });
    });
    expect(screen.getByText(/Popup eOTP/i)).toBeInTheDocument();
  });

  it('handles popup cancellation, API failure, and empty phone validation', async () => {
    mockSendAccountOtp.mockResolvedValueOnce({
      result: {
        challengeId: 'acc-pop-2',
        maskedTarget: '090****567',
        cooldownSeconds: 60,
        popupSession: 'eops_acc_2'
      }
    });
    mockOpenEotpPopup.mockRejectedValueOnce(Object.assign(new Error('Đóng popup'), { reason: 'close' }));

    const { unmount } = render(<AccountSettingsModal isOpen onClose={vi.fn()} initialTab="profile" />);
    await waitFor(() => {
      expect(mockGetAccountOtpStatus).toHaveBeenCalled();
    });
    fireEvent.click(screen.getByTestId('settings-send-sms-otp'));
    await waitFor(() => {
      expect(screen.getByText(/Đóng popup/i)).toBeInTheDocument();
    });
    unmount();

    mockSendAccountOtp.mockRejectedValueOnce(new Error('Giới hạn gửi OTP'));
    render(<AccountSettingsModal isOpen onClose={vi.fn()} initialTab="profile" />);
    await waitFor(() => {
      expect(mockGetAccountOtpStatus).toHaveBeenCalledTimes(2);
    });
    fireEvent.change(screen.getByTestId('settings-profile-phone'), { target: { value: '' } });
    fireEvent.click(screen.getByTestId('settings-send-sms-otp'));
    expect(screen.getByText(/Vui lòng nhập số điện thoại trước khi gửi mã OTP/i)).toBeInTheDocument();

    fireEvent.change(screen.getByTestId('settings-profile-phone'), { target: { value: '0901234567' } });
    fireEvent.click(screen.getByTestId('settings-send-sms-otp'));
    await waitFor(() => {
      expect(screen.getByText(/Giới hạn gửi OTP/i)).toBeInTheDocument();
    });
  });
});
