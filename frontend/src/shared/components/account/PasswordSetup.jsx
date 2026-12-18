import React, { useState } from 'react';
import { useAuth } from '../../../context/AuthContext';
import { validPassword, PASSWORD_HELP } from '../../../utils/passwordPolicy';
import './PasswordSetup.css';

export default function PasswordSetup() {
  const { changeOwnPassword, logout } = useAuth();
  const [current, setCurrent] = useState('');
  const [password, setPassword] = useState('');
  const [confirmation, setConfirmation] = useState('');
  const [error, setError] = useState('');
  const [busy, setBusy] = useState(false);
  async function submit(event) {
    event.preventDefault();
    if (busy) return;
    if (!validPassword(password)) {
      setError(PASSWORD_HELP);
      return;
    }
    if (password !== confirmation) {
      setError('Mật khẩu xác nhận không khớp.');
      return;
    }
    setBusy(true);
    setError('');
    try {
      await changeOwnPassword(current, password);
    } catch (e) {
      setError(e.message || 'Chưa đổi được mật khẩu. Vui lòng thử lại.');
    } finally {
      setBusy(false);
    }
  }
  return (
    <main className="password-setup">
      <section className="password-setup-card" aria-labelledby="password-setup-title">
        <p className="password-setup-brand">VERDANT · THIẾT LẬP TÀI KHOẢN</p>
        <h1 id="password-setup-title">Đổi mật khẩu khởi tạo</h1>
        <p>
          Hoàn tất bước này để bắt đầu sử dụng hệ thống. Sau khi đổi mật khẩu, hãy đăng nhập lại.
        </p>
        <form onSubmit={submit}>
          <label>
            Mật khẩu hiện tại
            <input
              type="password"
              autoComplete="current-password"
              required
              value={current}
              onChange={(e) => setCurrent(e.target.value)}
            />
          </label>
          <label>
            Mật khẩu mới
            <input
              type="password"
              autoComplete="new-password"
              required
              minLength={12}
              value={password}
              onChange={(e) => setPassword(e.target.value)}
            />
          </label>
          <small>{PASSWORD_HELP}</small>
          <label>
            Xác nhận mật khẩu mới
            <input
              type="password"
              autoComplete="new-password"
              required
              value={confirmation}
              onChange={(e) => setConfirmation(e.target.value)}
            />
          </label>
          {error && <p role="alert">{error}</p>}
          <button type="submit" disabled={busy}>
            {busy ? 'Đang cập nhật…' : 'Đổi mật khẩu'}
          </button>
          <button
            type="button"
            disabled={busy}
            onClick={async () => {
              try {
                await logout();
              } catch (e) {
                setError(e.message);
              }
            }}
          >
            Đăng xuất
          </button>
        </form>
      </section>
    </main>
  );
}
