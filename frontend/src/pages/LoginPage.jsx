import React, { useState } from "react";
import { api } from "../api";
export default function LoginPage({ onLogin, message }) {
  const [username, setUsername] = useState("");
  const [password, setPassword] = useState("");
  const [error, setError] = useState("");
  const [busy, setBusy] = useState(false);
  async function submit(event) {
    event.preventDefault();
    setBusy(true);
    setError("");
    try {
      onLogin(await api.login(username, password));
    } catch (e) {
      setError(
        e.status === 401 ? "Tên đăng nhập hoặc mật khẩu chưa đúng." : e.message,
      );
    } finally {
      setBusy(false);
    }
  }
  return (
    <main className="login-shell">
      <section className="login-intro">
        <div className="brand">
          V<span>VERDANT</span>
        </div>
        <p className="eyebrow">QUẢN LÝ VẬN TẢI</p>
        <h1>
          Một hành trình.
          <br />
          Thông tin rõ ràng.
        </h1>
        <p>
          Tạo đơn, phân công chuyến và theo dõi nhiên liệu trong một quy trình.
        </p>
        <div className="login-steps">
          <span>01 · Điều phối</span>
          <span>02 · Giao hàng</span>
          <span>03 · Đối soát</span>
        </div>
      </section>
      <section className="login-card">
        <h2>Đăng nhập</h2>
        <p>Dùng tài khoản được điều phối cấp.</p>
        {message && <p role="status">{message}</p>}
        {error && (
          <p className="alert" role="alert">
            {error}
          </p>
        )}
        <form onSubmit={submit}>
          <label>
            Tên đăng nhập
            <input
              value={username}
              onChange={(e) => setUsername(e.target.value)}
              autoComplete="username"
              required
              autoFocus
            />
          </label>
          <label>
            Mật khẩu
            <input
              type="password"
              value={password}
              onChange={(e) => setPassword(e.target.value)}
              autoComplete="current-password"
              required
            />
          </label>
          <button className="primary" disabled={busy}>
            {busy ? "Đang đăng nhập…" : "Đăng nhập"}
          </button>
        </form>
        <p className="muted">Hỗ trợ điều phối, tài xế và khách hàng.</p>
      </section>
    </main>
  );
}
