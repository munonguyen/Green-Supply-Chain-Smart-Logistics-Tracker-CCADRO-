import { BRAND_NAME } from '@/config/brand';
import React, { useEffect, useState } from 'react';
import AuthPageHeader from './AuthPageHeader';
import { Link, useNavigate, useSearchParams } from 'react-router-dom';
import { motion } from 'motion/react';
import {
  ArrowLeft,
  ArrowRight,
  CheckCircle2,
  Eye,
  EyeOff,
  KeyRound,
  Lock,
  Mail,
  Phone,
  ShieldCheck,
  User
} from 'lucide-react';
import { useAuth, getDefaultPortalPath } from '../../../../context/AuthContext';
import { api } from '../../../../services/api';
import { describeEotpPopupError, openEotpPopup } from '../../../../utils/eotpPopup';
import CcadroLogo from '../../../../shared/components/ui/CcadroLogo';
import { IMAGES, VIDEOS } from '../../shared/landingContent';

export default function LoginPage() {
  const navigate = useNavigate();
  const [searchParams] = useSearchParams();
  const requireBackend = searchParams.get('backend') === 'required';
  const { login } = useAuth();

  const [username, setUsername] = useState('');
  const [password, setPassword] = useState('');
  const [showPassword, setShowPassword] = useState(false);
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState('');

  // Forgot password OTP flow state
  const [mode, setMode] = useState('login'); // 'login' | 'forgot'
  const [forgotStep, setForgotStep] = useState(1); // 1: send OTP, 2: verify OTP, 3: reset password
  const [forgotChannel, setForgotChannel] = useState('EMAIL');
  const [forgotTarget, setForgotTarget] = useState('');
  const [forgotChallengeId, setForgotChallengeId] = useState('');
  const [forgotOtpCode, setForgotOtpCode] = useState('');
  const [forgotToken, setForgotToken] = useState('');
  const [forgotNewPassword, setForgotNewPassword] = useState('');
  const [forgotConfirmPassword, setForgotConfirmPassword] = useState('');
  const [forgotCooldown, setForgotCooldown] = useState(0);
  const [forgotBusy, setForgotBusy] = useState(false);
  const [forgotMessage, setForgotMessage] = useState(null);
  const [forgotSandboxCode, setForgotSandboxCode] = useState('');
  const [loginNotice, setLoginNotice] = useState('');

  useEffect(() => {
    if (forgotCooldown <= 0) return undefined;
    const timer = window.setInterval(() => {
      setForgotCooldown((prev) => (prev > 1 ? prev - 1 : 0));
    }, 1000);
    return () => window.clearInterval(timer);
  }, [forgotCooldown]);

  const openForgotPassword = () => {
    setMode('forgot');
    setForgotStep(1);
    setForgotTarget(username.includes('@') ? username.trim() : '');
    setForgotChallengeId('');
    setForgotOtpCode('');
    setForgotToken('');
    setForgotNewPassword('');
    setForgotConfirmPassword('');
    setForgotMessage(null);
    setForgotSandboxCode('');
    setError('');
  };

  const handleForgotSendOtp = async (e) => {
    if (e) e.preventDefault();
    const target = forgotTarget.trim();
    if (!target) {
      setForgotMessage({
        type: 'error',
        text: forgotChannel === 'EMAIL' ? 'Vui lòng nhập email tài khoản.' : 'Vui lòng nhập số điện thoại đã liên kết.'
      });
      return;
    }
    setForgotBusy(true);
    setForgotMessage(null);
    setForgotSandboxCode('');
    try {
      const res = await api.sendAuthOtp({ channel: forgotChannel, target, purpose: 'FORGOT_PASSWORD' });
      const data = res?.result || res;
      setForgotChallengeId(data?.challengeId || '');
      setForgotCooldown(Number(data?.cooldownSeconds) || 60);
      setForgotSandboxCode(data?.sandboxOtpCode || '');
      if (data?.popupSession) {
        setForgotMessage({
          type: 'success',
          text: `Đang mở cửa sổ xác thực OTP cho ${data?.maskedTarget || target}...`
        });
        try {
          const popupPayload = await openEotpPopup({ session: data.popupSession, lang: 'vi' });
          const verifyRes = await api.verifyAuthOtp({
            challengeId: data?.challengeId || undefined,
            channel: forgotChannel,
            target,
            purpose: 'FORGOT_PASSWORD',
            popupResult: popupPayload?.result
          });
          const verifyData = verifyRes?.result || verifyRes;
          setForgotToken(verifyData?.verificationToken || '');
          setForgotSandboxCode('');
          setForgotStep(3);
          setForgotMessage({ type: 'success', text: 'Xác thực OTP thành công qua Popup eOTP. Hãy đặt mật khẩu mới.' });
        } catch (popupErr) {
          setForgotMessage({
            type: popupErr?.reason === 'close' || popupErr?.reason === 'change_phone' ? 'info' : 'error',
            text: popupErr?.message || describeEotpPopupError(popupErr?.reason)
          });
        }
        return;
      }
      setForgotStep(2);
      setForgotMessage({
        type: 'success',
        text: `Đã gửi mã OTP tới ${data?.maskedTarget || target} (${data?.deliveryMode || 'SANDBOX'}).`
      });
    } catch (err) {
      setForgotMessage({ type: 'error', text: err?.message || 'Không thể gửi mã OTP khôi phục.' });
    } finally {
      setForgotBusy(false);
    }
  };

  const handleForgotVerifyOtp = async (e) => {
    e.preventDefault();
    if (!/^\d{6}$/.test(forgotOtpCode.trim())) {
      setForgotMessage({ type: 'error', text: 'Vui lòng nhập đúng mã OTP 6 chữ số.' });
      return;
    }
    setForgotBusy(true);
    setForgotMessage(null);
    try {
      const res = await api.verifyAuthOtp({
        challengeId: forgotChallengeId || undefined,
        channel: forgotChannel,
        target: forgotTarget.trim(),
        purpose: 'FORGOT_PASSWORD',
        otpCode: forgotOtpCode.trim()
      });
      const data = res?.result || res;
      setForgotToken(data?.verificationToken || '');
      setForgotSandboxCode('');
      setForgotStep(3);
      setForgotMessage({ type: 'success', text: 'Xác thực OTP thành công. Hãy đặt mật khẩu mới.' });
    } catch (err) {
      setForgotMessage({ type: 'error', text: err?.message || 'Mã OTP không đúng hoặc đã hết hạn.' });
    } finally {
      setForgotBusy(false);
    }
  };

  const handleForgotResetPassword = async (e) => {
    e.preventDefault();
    if (forgotNewPassword.length < 3) {
      setForgotMessage({ type: 'error', text: 'Mật khẩu mới tối thiểu 3 ký tự.' });
      return;
    }
    if (forgotNewPassword !== forgotConfirmPassword) {
      setForgotMessage({ type: 'error', text: 'Xác nhận mật khẩu mới không khớp.' });
      return;
    }
    setForgotBusy(true);
    setForgotMessage(null);
    try {
      await api.resetPasswordWithOtp({
        verificationToken: forgotToken,
        newPassword: forgotNewPassword
      });
      setLoginNotice('Đặt lại mật khẩu thành công. Vui lòng đăng nhập bằng mật khẩu mới.');
      setMode('login');
      setPassword('');
    } catch (err) {
      setForgotMessage({ type: 'error', text: err?.message || 'Không thể đặt lại mật khẩu. Vui lòng thử lại.' });
    } finally {
      setForgotBusy(false);
    }
  };

  const handleSubmit = async (e) => {
    e.preventDefault();
    setError('');
    setLoading(true);
    try {
      const authResult = await login(username.trim(), password, {
        requireBackend
      });
      navigate(authResult?.redirectTo || getDefaultPortalPath(authResult?.user || authResult));
    } catch (err) {
      setError(err?.message || 'Tên đăng nhập hoặc mật khẩu không chính xác.');
    } finally {
      setLoading(false);
    }
  };

  return (
    <div
      style={{
        minHeight: '100vh',
        position: 'relative',
        display: 'flex',
        flexDirection: 'column',
        justifyContent: 'space-between',
        color: '#f8fafc',
        overflow: 'hidden',
        isolation: 'isolate'
      }}
    >
      {/* Clear, High-Definition Logistics Background */}
      <div
        style={{
          position: 'fixed',
          inset: 0,
          zIndex: -3,
          backgroundColor: '#0b1324'
        }}
      >
        <video
          src={VIDEOS.portCorridor}
          poster={IMAGES.hero}
          autoPlay
          muted
          loop
          playsInline
          style={{
            width: '100%',
            height: '100%',
            objectFit: 'cover',
            objectPosition: 'center center',
            filter: 'brightness(0.92) contrast(1.06) saturate(1.08)'
          }}
        />
      </div>

      {/* Balanced Clear Vignette Overlay (Keeps background crisp & visible) */}
      <div
        style={{
          position: 'fixed',
          inset: 0,
          zIndex: -2,
          background:
            'radial-gradient(circle at 50% 45%, rgba(10, 18, 32, 0.38) 0%, rgba(7, 12, 22, 0.74) 100%), linear-gradient(180deg, rgba(7, 12, 22, 0.55) 0%, rgba(7, 12, 22, 0.35) 50%, rgba(7, 12, 22, 0.72) 100%)'
        }}
      />

      {/* Minimal Top Navigation Bar */}
      <AuthPageHeader />

      {/* Centered Login Card */}
      <main
        style={{
          flex: 1,
          display: 'flex',
          alignItems: 'center',
          justifyContent: 'center',
          padding: '16px 20px 40px'
        }}
      >
        <motion.div
          initial={{ opacity: 0, y: 18, scale: 0.98 }}
          animate={{ opacity: 1, y: 0, scale: 1 }}
          transition={{ duration: 0.35, ease: [0.22, 1, 0.36, 1] }}
          style={{
            width: '100%',
            maxWidth: 440,
            background: 'rgba(12, 19, 34, 0.88)',
            backdropFilter: 'blur(24px)',
            WebkitBackdropFilter: 'blur(24px)',
            borderRadius: 24,
            border: '1px solid rgba(255, 255, 255, 0.18)',
            padding: '36px 34px',
            boxShadow: '0 28px 70px -16px rgba(0, 0, 0, 0.75), 0 0 0 1px rgba(16, 185, 129, 0.16)'
          }}
        >
          {/* Card Header */}
          <div style={{ textAlign: 'center', marginBottom: 28 }}>
            <div style={{ display: 'inline-flex', marginBottom: 14 }}>
              <CcadroLogo size={48} />
            </div>
            <h1
              style={{
                fontSize: '1.6rem',
                fontWeight: 800,
                color: '#ffffff',
                letterSpacing: '-0.02em',
                marginBottom: 6
              }}
            >
              {mode === 'login' ? 'Đăng Nhập' : 'Khôi Phục Mật Khẩu'}
            </h1>
            <p
              style={{
                fontSize: '0.9rem',
                color: '#cbd5e1',
                margin: 0,
                lineHeight: 1.55
              }}
            >
              {mode === 'login'
                ? 'Nhập thông tin tài khoản của bạn để tiếp tục'
                : 'Xác thực OTP qua Email hoặc Số điện thoại để đặt lại mật khẩu'}
            </p>
          </div>

          {mode === 'forgot' ? (
            <div>
              {forgotStep === 1 && (
                <form onSubmit={(e) => { void handleForgotSendOtp(e); }}>
                  <div style={{ display: 'flex', gap: 8, marginBottom: 16 }}>
                    <button
                      type="button"
                      data-testid="forgot-channel-email"
                      onClick={() => {
                        setForgotChannel('EMAIL');
                        setForgotMessage(null);
                      }}
                      style={{
                        flex: 1,
                        padding: '10px',
                        borderRadius: 10,
                        border: forgotChannel === 'EMAIL' ? '1px solid #10b981' : '1px solid rgba(148,163,184,0.3)',
                        background: forgotChannel === 'EMAIL' ? 'rgba(16,185,129,0.2)' : 'rgba(15,23,42,0.7)',
                        color: forgotChannel === 'EMAIL' ? '#6ee7b7' : '#cbd5e1',
                        fontSize: '0.84rem',
                        fontWeight: 700,
                        cursor: 'pointer',
                        display: 'inline-flex',
                        alignItems: 'center',
                        justifyContent: 'center',
                        gap: 6
                      }}
                    >
                      <Mail size={15} /> Email
                    </button>
                    <button
                      type="button"
                      data-testid="forgot-channel-sms"
                      onClick={() => {
                        setForgotChannel('SMS');
                        setForgotMessage(null);
                      }}
                      style={{
                        flex: 1,
                        padding: '10px',
                        borderRadius: 10,
                        border: forgotChannel === 'SMS' ? '1px solid #10b981' : '1px solid rgba(148,163,184,0.3)',
                        background: forgotChannel === 'SMS' ? 'rgba(16,185,129,0.2)' : 'rgba(15,23,42,0.7)',
                        color: forgotChannel === 'SMS' ? '#6ee7b7' : '#cbd5e1',
                        fontSize: '0.84rem',
                        fontWeight: 700,
                        cursor: 'pointer',
                        display: 'inline-flex',
                        alignItems: 'center',
                        justifyContent: 'center',
                        gap: 6
                      }}
                    >
                      <Phone size={15} /> SĐT (SMS)
                    </button>
                  </div>

                  <div style={{ marginBottom: 18 }}>
                    <label htmlFor="forgot-target" style={{ display: 'block', fontSize: '0.84rem', fontWeight: 600, color: '#e2e8f0', marginBottom: 8 }}>
                      {forgotChannel === 'EMAIL' ? 'Email đăng ký tài khoản' : 'Số điện thoại đã liên kết'}
                    </label>
                    <input
                      id="forgot-target"
                      data-testid="forgot-target-input"
                      type={forgotChannel === 'EMAIL' ? 'email' : 'tel'}
                      required
                      value={forgotTarget}
                      onChange={(e) => setForgotTarget(e.target.value)}
                      placeholder={forgotChannel === 'EMAIL' ? 'name@company.vn' : '0909 123 456'}
                      style={{
                        width: '100%',
                        padding: '12px 14px',
                        borderRadius: 12,
                        background: 'rgba(15, 23, 42, 0.92)',
                        border: '1px solid rgba(148, 163, 184, 0.32)',
                        color: '#ffffff',
                        fontSize: '0.92rem',
                        outline: 'none'
                      }}
                    />
                  </div>

                  {forgotMessage && (
                    <div
                      style={{
                        padding: '10px 12px',
                        borderRadius: 10,
                        marginBottom: 14,
                        fontSize: '0.82rem',
                        background: forgotMessage.type === 'success' ? 'rgba(16,185,129,0.16)' : 'rgba(239,68,68,0.16)',
                        color: forgotMessage.type === 'success' ? '#6ee7b7' : '#fecaca'
                      }}
                    >
                      {forgotMessage.text}
                    </div>
                  )}

                  <button
                    type="submit"
                    data-testid="forgot-send-otp-btn"
                    disabled={forgotBusy || forgotCooldown > 0}
                    style={{
                      width: '100%',
                      padding: '12px 18px',
                      borderRadius: 12,
                      border: 'none',
                      fontWeight: 700,
                      fontSize: '0.92rem',
                      cursor: forgotBusy || forgotCooldown > 0 ? 'not-allowed' : 'pointer',
                      background: 'linear-gradient(135deg, #10b981 0%, #059669 100%)',
                      color: '#ffffff'
                    }}
                  >
                    {forgotBusy ? 'Đang gửi mã OTP...' : forgotCooldown > 0 ? `Gửi lại sau (${forgotCooldown}s)` : 'Gửi mã OTP xác thực'}
                  </button>
                </form>
              )}

              {forgotStep === 2 && (
                <form onSubmit={(e) => { void handleForgotVerifyOtp(e); }}>
                  <div style={{ marginBottom: 14 }}>
                    <label htmlFor="forgot-otp-input" style={{ display: 'block', fontSize: '0.84rem', fontWeight: 600, color: '#e2e8f0', marginBottom: 8 }}>
                      Nhập mã OTP gồm 6 chữ số
                    </label>
                    <input
                      id="forgot-otp-input"
                      data-testid="forgot-otp-input"
                      type="text"
                      inputMode="numeric"
                      maxLength={6}
                      required
                      value={forgotOtpCode}
                      onChange={(e) => setForgotOtpCode(e.target.value.replace(/\D/g, '').slice(0, 6))}
                      placeholder="••••••"
                      style={{
                        width: '100%',
                        padding: '12px 14px',
                        borderRadius: 12,
                        background: 'rgba(15, 23, 42, 0.92)',
                        border: '1px solid rgba(148, 163, 184, 0.32)',
                        color: '#ffffff',
                        fontSize: '1.2rem',
                        letterSpacing: '0.35em',
                        textAlign: 'center',
                        fontWeight: 800,
                        outline: 'none'
                      }}
                    />
                  </div>

                  {forgotSandboxCode && (
                    <div
                      style={{
                        marginBottom: 12,
                        padding: '8px 10px',
                        borderRadius: 8,
                        background: 'rgba(245,158,11,0.16)',
                        border: '1px solid rgba(245,158,11,0.35)',
                        color: '#fde68a',
                        fontSize: '0.78rem',
                        display: 'flex',
                        justifyContent: 'space-between',
                        alignItems: 'center'
                      }}
                    >
                      <span>Chế độ SANDBOX — mã: <strong>{forgotSandboxCode}</strong></span>
                      <button
                        type="button"
                        onClick={() => setForgotOtpCode(forgotSandboxCode)}
                        style={{ padding: '3px 8px', borderRadius: 6, border: '1px solid rgba(251,191,36,0.5)', background: 'transparent', color: '#fde68a', fontSize: '0.72rem', fontWeight: 700, cursor: 'pointer' }}
                      >
                        Điền nhanh
                      </button>
                    </div>
                  )}

                  {forgotMessage && (
                    <div
                      style={{
                        padding: '10px 12px',
                        borderRadius: 10,
                        marginBottom: 14,
                        fontSize: '0.82rem',
                        background: forgotMessage.type === 'success' ? 'rgba(16,185,129,0.16)' : 'rgba(239,68,68,0.16)',
                        color: forgotMessage.type === 'success' ? '#6ee7b7' : '#fecaca'
                      }}
                    >
                      {forgotMessage.text}
                    </div>
                  )}

                  <div style={{ display: 'flex', gap: 8 }}>
                    <button
                      type="button"
                      disabled={forgotBusy || forgotCooldown > 0}
                      onClick={() => {
                        void handleForgotSendOtp();
                      }}
                      style={{
                        padding: '12px 14px',
                        borderRadius: 12,
                        border: '1px solid rgba(148,163,184,0.35)',
                        background: 'transparent',
                        color: '#cbd5e1',
                        fontSize: '0.82rem',
                        fontWeight: 700,
                        cursor: forgotBusy || forgotCooldown > 0 ? 'not-allowed' : 'pointer'
                      }}
                    >
                      {forgotCooldown > 0 ? `${forgotCooldown}s` : 'Gửi lại'}
                    </button>
                    <button
                      type="submit"
                      data-testid="forgot-verify-otp-btn"
                      disabled={forgotBusy || forgotOtpCode.length !== 6}
                      style={{
                        flex: 1,
                        padding: '12px 18px',
                        borderRadius: 12,
                        border: 'none',
                        fontWeight: 700,
                        fontSize: '0.92rem',
                        cursor: forgotBusy || forgotOtpCode.length !== 6 ? 'not-allowed' : 'pointer',
                        background: 'linear-gradient(135deg, #10b981 0%, #059669 100%)',
                        color: '#ffffff',
                        display: 'inline-flex',
                        alignItems: 'center',
                        justifyContent: 'center',
                        gap: 6
                      }}
                    >
                      <ShieldCheck size={16} />
                      <span>{forgotBusy ? 'Đang xác thực...' : 'Xác thực OTP'}</span>
                    </button>
                  </div>
                </form>
              )}

              {forgotStep === 3 && (
                <form onSubmit={(e) => { void handleForgotResetPassword(e); }}>
                  <div style={{ marginBottom: 14 }}>
                    <label htmlFor="forgot-new-password" style={{ display: 'block', fontSize: '0.84rem', fontWeight: 600, color: '#e2e8f0', marginBottom: 6 }}>
                      Mật khẩu mới
                    </label>
                    <input
                      id="forgot-new-password"
                      data-testid="forgot-new-password-input"
                      type="password"
                      required
                      minLength={3}
                      value={forgotNewPassword}
                      onChange={(e) => setForgotNewPassword(e.target.value)}
                      placeholder="Nhập mật khẩu mới..."
                      style={{ width: '100%', padding: '12px 14px', borderRadius: 12, background: 'rgba(15, 23, 42, 0.92)', border: '1px solid rgba(148, 163, 184, 0.32)', color: '#ffffff', fontSize: '0.92rem', outline: 'none' }}
                    />
                  </div>
                  <div style={{ marginBottom: 18 }}>
                    <label htmlFor="forgot-confirm-password" style={{ display: 'block', fontSize: '0.84rem', fontWeight: 600, color: '#e2e8f0', marginBottom: 6 }}>
                      Xác nhận mật khẩu mới
                    </label>
                    <input
                      id="forgot-confirm-password"
                      data-testid="forgot-confirm-password-input"
                      type="password"
                      required
                      minLength={3}
                      value={forgotConfirmPassword}
                      onChange={(e) => setForgotConfirmPassword(e.target.value)}
                      placeholder="Nhập lại mật khẩu mới..."
                      style={{ width: '100%', padding: '12px 14px', borderRadius: 12, background: 'rgba(15, 23, 42, 0.92)', border: '1px solid rgba(148, 163, 184, 0.32)', color: '#ffffff', fontSize: '0.92rem', outline: 'none' }}
                    />
                  </div>

                  {forgotMessage && (
                    <div
                      style={{
                        padding: '10px 12px',
                        borderRadius: 10,
                        marginBottom: 14,
                        fontSize: '0.82rem',
                        background: forgotMessage.type === 'success' ? 'rgba(16,185,129,0.16)' : 'rgba(239,68,68,0.16)',
                        color: forgotMessage.type === 'success' ? '#6ee7b7' : '#fecaca'
                      }}
                    >
                      {forgotMessage.text}
                    </div>
                  )}

                  <button
                    type="submit"
                    data-testid="forgot-reset-submit-btn"
                    disabled={forgotBusy}
                    style={{
                      width: '100%',
                      padding: '12px 18px',
                      borderRadius: 12,
                      border: 'none',
                      fontWeight: 700,
                      fontSize: '0.92rem',
                      cursor: forgotBusy ? 'wait' : 'pointer',
                      background: 'linear-gradient(135deg, #10b981 0%, #059669 100%)',
                      color: '#ffffff'
                    }}
                  >
                    {forgotBusy ? 'Đang cập nhật mật khẩu...' : 'Đặt lại mật khẩu'}
                  </button>
                </form>
              )}

              <button
                type="button"
                onClick={() => setMode('login')}
                style={{
                  marginTop: 18,
                  width: '100%',
                  background: 'none',
                  border: 'none',
                  color: '#94a3b8',
                  fontSize: '0.84rem',
                  fontWeight: 600,
                  cursor: 'pointer',
                  display: 'inline-flex',
                  alignItems: 'center',
                  justifyContent: 'center',
                  gap: 6
                }}
              >
                <ArrowLeft size={14} /> Quay lại đăng nhập
              </button>
            </div>
          ) : (
          <form onSubmit={handleSubmit}>
            {loginNotice && (
              <div
                style={{
                  padding: '11px 14px',
                  borderRadius: 12,
                  background: 'rgba(16, 185, 129, 0.16)',
                  border: '1px solid rgba(16, 185, 129, 0.4)',
                  color: '#6ee7b7',
                  fontSize: '0.84rem',
                  lineHeight: 1.5,
                  marginBottom: 18,
                  display: 'flex',
                  alignItems: 'center',
                  gap: 8
                }}
              >
                <CheckCircle2 size={16} />
                <span>{loginNotice}</span>
              </div>
            )}
            <div style={{ marginBottom: 18 }}>
              <label
                htmlFor="login-username"
                style={{
                  display: 'block',
                  fontSize: '0.84rem',
                  fontWeight: 600,
                  color: '#e2e8f0',
                  marginBottom: 8
                }}
              >
                Tên đăng nhập hoặc Email
              </label>
              <div style={{ position: 'relative' }}>
                <User
                  size={17}
                  color="#94a3b8"
                  style={{
                    position: 'absolute',
                    left: 14,
                    top: '50%',
                    transform: 'translateY(-50%)',
                    pointerEvents: 'none'
                  }}
                />
                <input
                  id="login-username"
                  type="text"
                  value={username}
                  onChange={(e) => setUsername(e.target.value)}
                  placeholder="Nhập tên đăng nhập hoặc email..."
                  autoComplete="username"
                  required
                  style={{
                    width: '100%',
                    padding: '12px 14px 12px 42px',
                    borderRadius: 12,
                    background: 'rgba(15, 23, 42, 0.92)',
                    border: '1px solid rgba(148, 163, 184, 0.32)',
                    color: '#ffffff',
                    fontSize: '0.92rem',
                    outline: 'none',
                    transition: 'border-color 0.2s ease'
                  }}
                />
              </div>
            </div>

            <div style={{ marginBottom: 22 }}>
              <div style={{ display: 'flex', alignItems: 'center', justifyContent: 'space-between', marginBottom: 8 }}>
                <label
                  htmlFor="login-password"
                  style={{
                    fontSize: '0.84rem',
                    fontWeight: 600,
                    color: '#e2e8f0'
                  }}
                >
                  Mật khẩu
                </label>
                <button
                  type="button"
                  data-testid="login-forgot-password-btn"
                  onClick={openForgotPassword}
                  style={{
                    background: 'none',
                    border: 'none',
                    color: '#34d399',
                    fontSize: '0.78rem',
                    fontWeight: 700,
                    cursor: 'pointer',
                    padding: 0
                  }}
                >
                  Quên mật khẩu?
                </button>
              </div>
              <div style={{ position: 'relative' }}>
                <KeyRound
                  size={17}
                  color="#94a3b8"
                  style={{
                    position: 'absolute',
                    left: 14,
                    top: '50%',
                    transform: 'translateY(-50%)',
                    pointerEvents: 'none'
                  }}
                />
                <input
                  id="login-password"
                  type={showPassword ? 'text' : 'password'}
                  value={password}
                  onChange={(e) => setPassword(e.target.value)}
                  placeholder="Nhập mật khẩu của bạn..."
                  autoComplete="current-password"
                  required
                  style={{
                    width: '100%',
                    padding: '12px 42px 12px 42px',
                    borderRadius: 12,
                    background: 'rgba(15, 23, 42, 0.92)',
                    border: '1px solid rgba(148, 163, 184, 0.32)',
                    color: '#ffffff',
                    fontSize: '0.92rem',
                    outline: 'none',
                    transition: 'border-color 0.2s ease'
                  }}
                />
                <button
                  type="button"
                  onClick={() => setShowPassword((prev) => !prev)}
                  aria-label={showPassword ? 'Ẩn mật khẩu' : 'Hiện mật khẩu'}
                  style={{
                    position: 'absolute',
                    right: 12,
                    top: '50%',
                    transform: 'translateY(-50%)',
                    background: 'none',
                    border: 'none',
                    color: '#94a3b8',
                    cursor: 'pointer',
                    padding: 4,
                    display: 'inline-flex',
                    alignItems: 'center'
                  }}
                >
                  {showPassword ? <EyeOff size={17} /> : <Eye size={17} />}
                </button>
              </div>
            </div>
{requireBackend && (
              <p role="status" style={{ color: '#bae6fd', lineHeight: 1.5 }}>
                Đăng nhập với máy chủ để khôi phục chat trực tuyến. Phiên cục bộ không thể gửi tin đến người khác.
              </p>
            )}
            {error && (
              <div
                style={{
                  padding: '11px 14px',
                  borderRadius: 12,
                  background: 'rgba(239, 68, 68, 0.16)',
                  border: '1px solid rgba(239, 68, 68, 0.4)',
                  color: '#fecaca',
                  fontSize: '0.84rem',
                  lineHeight: 1.5,
                  marginBottom: 18
                }}
              >
                {error}
              </div>
            )}

            <button
              type="submit"
              disabled={loading}
              style={{
                width: '100%',
                padding: '13px 20px',
                borderRadius: 12,
                border: 'none',
                fontWeight: 700,
                fontSize: '0.95rem',
                cursor: loading ? 'wait' : 'pointer',
                display: 'flex',
                alignItems: 'center',
                justifyContent: 'center',
                gap: 8,
                background: 'linear-gradient(135deg, #10b981 0%, #059669 100%)',
                color: '#ffffff',
                boxShadow: '0 12px 28px -8px rgba(16, 185, 129, 0.6)',
                transition: 'transform 0.2s ease, box-shadow 0.2s ease'
              }}
            >
              <Lock size={16} />
              <span>{loading ? 'Đang đăng nhập...' : 'Đăng Nhập'}</span>
              <ArrowRight size={16} />
            </button>
          </form>
          )}

          {/* Card Footer */}
          <div
            style={{
              marginTop: 24,
              paddingTop: 20,
              borderTop: '1px solid rgba(255, 255, 255, 0.1)',
              textAlign: 'center',
              fontSize: '0.88rem',
              color: '#cbd5e1'
            }}
          >
            Bạn chưa có tài khoản?{' '}
            <Link
              to="/register"
              style={{
                color: '#34d399',
                fontWeight: 700,
                marginLeft: 4
              }}
            >
              Đăng ký ngay
            </Link>
          </div>
        </motion.div>
      </main>

      {/* Subtle Bottom Copyright */}
      <footer
        style={{
          textAlign: 'center',
          padding: '14px 20px',
          fontSize: '0.78rem',
          color: 'rgba(226, 232, 240, 0.7)'
        }}
      >
        © {new Date().getFullYear()} {BRAND_NAME} Green Supply Chain Platform. All rights reserved.
      </footer>
    </div>
  );
}
