import React from 'react';
import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import LoginPage from '../systems/public/features/auth/LoginPage';
import RegisterPage from '../systems/public/features/auth/RegisterPage';

const mockLogin = vi.fn();
const mockRegisterUser = vi.fn();
const mockNavigate = vi.fn();
const mockSendAuthOtp = vi.fn();
const mockVerifyAuthOtp = vi.fn();
const mockResetPasswordWithOtp = vi.fn();
const mockOpenEotpPopup = vi.fn();

vi.mock('react-router-dom', async () => {
  const actual = await vi.importActual('react-router-dom');
  return {
    ...actual,
    useNavigate: () => mockNavigate
  };
});

vi.mock('../context/AuthContext', () => ({
  useAuth: () => ({
    login: mockLogin,
    registerUser: mockRegisterUser
  }),
  getDefaultPortalPath: () => '/customer'
}));

vi.mock('../config/turnstile', () => ({
  isTurnstileEnabled: () => false,
  getTurnstileSiteKey: () => '',
  TURNSTILE_SITE_KEY: ''
}));

vi.mock('../services/api', () => ({
  api: {
    sendAuthOtp: (...args) => mockSendAuthOtp(...args),
    verifyAuthOtp: (...args) => mockVerifyAuthOtp(...args),
    resetPasswordWithOtp: (...args) => mockResetPasswordWithOtp(...args)
  }
}));

vi.mock('../utils/eotpPopup', () => ({
  openEotpPopup: (...args) => mockOpenEotpPopup(...args),
  describeEotpPopupError: (reason) => `popup_error_${reason}`
}));

describe('Auth Email & SMS OTP Flows', () => {
  beforeEach(() => {
    vi.clearAllMocks();
  });

  it('sends and verifies Email OTP during registration and passes token to registerUser', async () => {
    mockSendAuthOtp.mockResolvedValueOnce({
      result: {
        challengeId: 'ch-123',
        channel: 'EMAIL',
        maskedTarget: 'a***e@logivern.online',
        cooldownSeconds: 60,
        deliveryMode: 'SANDBOX',
        sandboxOtpCode: '123456'
      }
    });
    mockVerifyAuthOtp.mockResolvedValueOnce({
      result: {
        verified: true,
        verificationToken: 'ver-tok-xyz'
      }
    });
    mockRegisterUser.mockResolvedValueOnce({ success: true });

    render(
      <MemoryRouter>
        <RegisterPage />
      </MemoryRouter>
    );

    fireEvent.change(screen.getByLabelText(/Họ và tên/i), { target: { value: 'Alice Nguyen' } });
    fireEvent.change(screen.getByLabelText(/Tên doanh nghiệp/i), { target: { value: 'ABC Logistics' } });
    fireEvent.change(screen.getByLabelText(/Tên đăng nhập/i), { target: { value: 'alice_b2b' } });
    fireEvent.change(screen.getByLabelText(/Số điện thoại/i), { target: { value: '0901234567' } });
    fireEvent.change(screen.getByLabelText(/Email liên hệ/i), { target: { value: 'alice@logivern.online' } });
    fireEvent.change(screen.getByLabelText(/^Mật khẩu/i), { target: { value: 'pass123' } });
    fireEvent.change(screen.getByLabelText(/Xác nhận mật khẩu/i), { target: { value: 'pass123' } });

    fireEvent.click(screen.getByTestId('reg-otp-send-btn'));
    await waitFor(() => {
      expect(mockSendAuthOtp).toHaveBeenCalledWith({
        channel: 'EMAIL',
        target: 'alice@logivern.online',
        purpose: 'REGISTER'
      });
    });

    fireEvent.change(screen.getByTestId('reg-otp-input'), { target: { value: '123456' } });
    fireEvent.click(screen.getByTestId('reg-otp-verify-btn'));
    await waitFor(() => {
      expect(screen.getByTestId('reg-otp-verified-badge')).toBeInTheDocument();
    });

    fireEvent.click(screen.getByRole('button', { name: /Đăng Ký Tài Khoản/i }));
    await waitFor(() => {
      expect(mockRegisterUser).toHaveBeenCalledWith(
        expect.objectContaining({
          email: 'alice@logivern.online',
          phone: '0901234567',
          otpChannel: 'EMAIL',
          otpVerificationToken: 'ver-tok-xyz'
        })
      );
    });
  });

  it('completes 3-step Forgot Password flow via SMS OTP on LoginPage', async () => {
    mockSendAuthOtp.mockResolvedValueOnce({
      result: {
        challengeId: 'ch-sms',
        channel: 'SMS',
        maskedTarget: '090****567',
        cooldownSeconds: 60,
        deliveryMode: 'SANDBOX',
        sandboxOtpCode: '654321'
      }
    });
    mockVerifyAuthOtp.mockResolvedValueOnce({
      result: {
        verified: true,
        verificationToken: 'reset-tok-999'
      }
    });
    mockResetPasswordWithOtp.mockResolvedValueOnce({ result: null });

    render(
      <MemoryRouter>
        <LoginPage />
      </MemoryRouter>
    );

    fireEvent.click(screen.getByTestId('login-forgot-password-btn'));
    fireEvent.click(screen.getByTestId('forgot-channel-sms'));
    fireEvent.change(screen.getByTestId('forgot-target-input'), { target: { value: '0901234567' } });
    fireEvent.click(screen.getByTestId('forgot-send-otp-btn'));

    await waitFor(() => {
      expect(mockSendAuthOtp).toHaveBeenCalledWith({
        channel: 'SMS',
        target: '0901234567',
        purpose: 'FORGOT_PASSWORD'
      });
    });

    fireEvent.change(screen.getByTestId('forgot-otp-input'), { target: { value: '654321' } });
    fireEvent.click(screen.getByTestId('forgot-verify-otp-btn'));

    await waitFor(() => {
      expect(screen.getByTestId('forgot-new-password-input')).toBeInTheDocument();
    });

    fireEvent.change(screen.getByTestId('forgot-new-password-input'), { target: { value: 'newPass123' } });
    fireEvent.change(screen.getByTestId('forgot-confirm-password-input'), { target: { value: 'newPass123' } });
    fireEvent.click(screen.getByTestId('forgot-reset-submit-btn'));

    await waitFor(() => {
      expect(mockResetPasswordWithOtp).toHaveBeenCalledWith({
        verificationToken: 'reset-tok-999',
        newPassword: 'newPass123'
      });
    });
    expect(screen.getByText(/Đặt lại mật khẩu thành công/i)).toBeInTheDocument();
  });

  it('opens eOTP popup and confirms popupResult on server during SMS registration', async () => {
    mockSendAuthOtp.mockResolvedValueOnce({
      result: {
        challengeId: 'ch-popup',
        channel: 'SMS',
        maskedTarget: '090****567',
        cooldownSeconds: 60,
        deliveryMode: 'SANDBOX',
        popupSession: 'eops_live_session'
      }
    });
    mockOpenEotpPopup.mockResolvedValueOnce({
      result: 'eopr_verified_result',
      session: 'eops_live_session'
    });
    mockVerifyAuthOtp.mockResolvedValueOnce({
      result: {
        verified: true,
        verificationToken: 'ver-tok-popup'
      }
    });

    render(
      <MemoryRouter>
        <RegisterPage />
      </MemoryRouter>
    );

    fireEvent.click(screen.getByTestId('reg-otp-channel-sms'));
    fireEvent.change(screen.getByLabelText(/Số điện thoại/i), { target: { value: '0901234567' } });
    fireEvent.click(screen.getByTestId('reg-otp-send-btn'));

    await waitFor(() => {
      expect(mockOpenEotpPopup).toHaveBeenCalledWith({
        session: 'eops_live_session',
        lang: 'vi'
      });
    });

    await waitFor(() => {
      expect(mockVerifyAuthOtp).toHaveBeenCalledWith({
        challengeId: 'ch-popup',
        channel: 'SMS',
        target: '0901234567',
        purpose: 'REGISTER',
        popupResult: 'eopr_verified_result'
      });
    });
    expect(screen.getByTestId('reg-otp-verified-badge')).toBeInTheDocument();
  });

  it('handles Forgot Password via eOTP popup and popup close error on LoginPage', async () => {
    mockSendAuthOtp
      .mockResolvedValueOnce({
        result: {
          challengeId: 'ch-forgot-pop',
          channel: 'SMS',
          maskedTarget: '090****567',
          cooldownSeconds: 60,
          popupSession: 'eops_forgot_1'
        }
      })
      .mockResolvedValueOnce({
        result: {
          challengeId: 'ch-forgot-pop-2',
          channel: 'SMS',
          maskedTarget: '090****567',
          cooldownSeconds: 60,
          popupSession: 'eops_forgot_2'
        }
      });
    mockOpenEotpPopup
      .mockRejectedValueOnce(Object.assign(new Error('Người dùng đóng popup'), { reason: 'close' }))
      .mockResolvedValueOnce({ result: 'eopr_forgot_ok' });
    mockVerifyAuthOtp.mockResolvedValueOnce({
      result: {
        verified: true,
        verificationToken: 'reset-pop-tok'
      }
    });

    const { unmount } = render(
      <MemoryRouter>
        <LoginPage />
      </MemoryRouter>
    );

    fireEvent.click(screen.getByTestId('login-forgot-password-btn'));
    fireEvent.click(screen.getByTestId('forgot-channel-sms'));
    fireEvent.change(screen.getByTestId('forgot-target-input'), { target: { value: '0901234567' } });
    fireEvent.click(screen.getByTestId('forgot-send-otp-btn'));
    await waitFor(() => {
      expect(screen.getByText(/Người dùng đóng popup/i)).toBeInTheDocument();
    });
    unmount();

    render(
      <MemoryRouter>
        <LoginPage />
      </MemoryRouter>
    );
    fireEvent.click(screen.getByTestId('login-forgot-password-btn'));
    fireEvent.click(screen.getByTestId('forgot-channel-sms'));
    fireEvent.change(screen.getByTestId('forgot-target-input'), { target: { value: '0901234567' } });
    fireEvent.click(screen.getByTestId('forgot-send-otp-btn'));
    await waitFor(() => {
      expect(screen.getByTestId('forgot-new-password-input')).toBeInTheDocument();
    });
  });

  it('handles popup cancellation error gracefully during SMS registration', async () => {
    mockSendAuthOtp.mockResolvedValueOnce({
      result: {
        challengeId: 'ch-pop-err',
        channel: 'SMS',
        maskedTarget: '090****567',
        cooldownSeconds: 60,
        popupSession: 'eops_cancel'
      }
    });
    mockOpenEotpPopup.mockRejectedValueOnce(
      Object.assign(new Error('Người dùng hủy xác thực'), { reason: 'change_phone' })
    );

    render(
      <MemoryRouter>
        <RegisterPage />
      </MemoryRouter>
    );

    fireEvent.click(screen.getByTestId('reg-otp-channel-sms'));
    fireEvent.change(screen.getByLabelText(/Số điện thoại/i), { target: { value: '0901234567' } });
    fireEvent.click(screen.getByTestId('reg-otp-send-btn'));

    await waitFor(() => {
      expect(screen.getByText(/Người dùng hủy xác thực/i)).toBeInTheDocument();
    });
  });
});
