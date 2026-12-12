import React, { useCallback, useEffect, useState } from "react";
import { api } from "../api";
import { roles } from "../labels";
export default function AccountsPage({ onError }) {
  const [role, setRole] = useState("DRIVER");
  const [rows, setRows] = useState([]);
  const [busy, setBusy] = useState(false);
  const [notice, setNotice] = useState("");
  const load = useCallback(() => api.accounts(role).then(setRows), [role]);
  useEffect(() => {
    load().catch(onError);
  }, [load, onError]);
  async function create(event) {
    event.preventDefault();
    const element = event.currentTarget;
    const data = new FormData(element);
    setBusy(true);
    onError(null);
    setNotice("");
    try {
      await api.createAccount({
        username: data.get("username").trim(),
        password: data.get("password"),
        displayName: data.get("displayName").trim(),
        role: data.get("role"),
      });
      element.reset();
      await load();
      setNotice(
        "Đã tạo tài khoản. Chuyển mật khẩu cho người dùng qua kênh phù hợp.",
      );
    } catch (e) {
      onError(e);
    } finally {
      setBusy(false);
    }
  }
  return (
    <>
      <div className="page-heading">
        <div>
          <p className="eyebrow">PHÂN CÔNG VÀ TRUY CẬP</p>
          <h1>Tài khoản</h1>
          <p>Ba vai trò cố định, không cần cấu hình ma trận quyền.</p>
        </div>
      </div>
      {notice && (
        <p className="notice" role="status">
          {notice}
        </p>
      )}
      <div className="detail-grid">
        <section className="panel">
          <h2>Cấp tài khoản</h2>
          <form onSubmit={create}>
            <label>
              Họ tên
              <input name="displayName" maxLength={100} required />
            </label>
            <label>
              Tên đăng nhập
              <input
                name="username"
                minLength={3}
                maxLength={40}
                pattern="[a-zA-Z0-9_.-]+"
                autoComplete="off"
                required
              />
            </label>
            <label>
              Mật khẩu ban đầu
              <input
                name="password"
                type="password"
                minLength={12}
                maxLength={72}
                autoComplete="new-password"
                required
              />
            </label>
            <label>
              Vai trò
              <select name="role" defaultValue="DRIVER">
                {Object.entries(roles).map(([key, label]) => (
                  <option key={key} value={key}>
                    {label}
                  </option>
                ))}
              </select>
            </label>
            <button className="primary" disabled={busy}>
              Tạo tài khoản
            </button>
          </form>
        </section>
        <section className="panel">
          <label>
            Xem nhóm
            <select value={role} onChange={(e) => setRole(e.target.value)}>
              {Object.entries(roles).map(([key, label]) => (
                <option key={key} value={key}>
                  {label}
                </option>
              ))}
            </select>
          </label>
          <div className="table-scroll">
            <table>
              <thead>
                <tr>
                  <th>Họ tên</th>
                  <th>Đăng nhập</th>
                  <th>Vai trò</th>
                </tr>
              </thead>
              <tbody>
                {rows.map((row) => (
                  <tr key={row.id}>
                    <td>{row.displayName}</td>
                    <td>{row.username}</td>
                    <td>{roles[row.role]}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
          {!rows.length && (
            <p className="empty">Chưa có tài khoản trong nhóm này.</p>
          )}
        </section>
      </div>
    </>
  );
}
