import React, { useCallback, useEffect, useState } from "react";
import { api } from "./api";
import { roles } from "./labels";
import LoginPage from "./pages/LoginPage";
import ShipmentsPage from "./pages/ShipmentsPage";
import ShipmentDetail from "./pages/ShipmentDetail";
import VehiclesPage from "./pages/VehiclesPage";
import AccountsPage from "./pages/AccountsPage";
import ReportsPage from "./pages/ReportsPage";
export default function App() {
  const [user, setUser] = useState(null);
  const [loading, setLoading] = useState(true);
  const [page, setPage] = useState("shipments");
  const [selected, setSelected] = useState(null);
  const [error, setError] = useState("");
  const [message, setMessage] = useState("");
  useEffect(() => {
    api
      .me()
      .then(setUser)
      .catch((e) => {
        if (e.status !== 401) setError(e.message);
      })
      .finally(() => setLoading(false));
  }, []);
  const onError = useCallback((e) => {
    setError(e?.message || "");
    if (e?.status === 401) {
      setUser(null);
      setSelected(null);
      setMessage("Phiên đã hết hạn. Đăng nhập lại để tiếp tục.");
    }
  }, []);
  function navigate(value) {
    setPage(value);
    setSelected(null);
    setError("");
  }
  async function logout() {
    try {
      await api.logout();
      setUser(null);
      setSelected(null);
      setPage("shipments");
      setMessage("Đã đăng xuất.");
    } catch (e) {
      onError(e);
    }
  }
  if (loading) return <main className="loading">Đang mở Verdant…</main>;
  if (!user)
    return (
      <LoginPage
        message={error || message}
        onLogin={(value) => {
          setUser(value);
          setPage("shipments");
          setSelected(null);
          setError("");
          setMessage("");
        }}
      />
    );
  return (
    <div className="app-shell">
      <aside className="sidebar">
        <div className="brand">
          V<span>VERDANT</span>
        </div>
        <p className="sidebar-caption">Vận tải hàng khô · Diesel</p>
        <nav aria-label="Điều hướng chính">
          <button
            className={page === "shipments" ? "active" : ""}
            onClick={() => navigate("shipments")}
          >
            Đơn vận chuyển
          </button>
          {user.role === "OPERATOR" && (
            <>
              <button
                className={page === "vehicles" ? "active" : ""}
                onClick={() => navigate("vehicles")}
              >
                Đội xe
              </button>
              <button
                className={page === "accounts" ? "active" : ""}
                onClick={() => navigate("accounts")}
              >
                Tài khoản
              </button>
              <button
                className={page === "reports" ? "active" : ""}
                onClick={() => navigate("reports")}
              >
                Báo cáo CO₂
              </button>
            </>
          )}
        </nav>
        <div className="sidebar-footer">
          <span>QUY TRÌNH</span>
          <p>Đơn hàng → phân công → giao hàng → đối soát.</p>
        </div>
      </aside>
      <div className="workspace">
        <header className="topbar">
          <span className="muted">
            Không gian {roles[user.role].toLowerCase()}
          </span>
          <div className="user-menu">
            <strong>{user.displayName}</strong>
            <button onClick={logout}>Đăng xuất</button>
          </div>
        </header>
        <main className="page-content">
          {error && (
            <div className="alert" role="alert">
              {error}
              <button
                className="text-button"
                onClick={() => setError("")}
                aria-label="Đóng thông báo"
              >
                ×
              </button>
            </div>
          )}
          {page === "shipments" &&
            (selected ? (
              <ShipmentDetail
                key={selected}
                id={selected}
                user={user}
                onBack={() => setSelected(null)}
                onError={onError}
              />
            ) : (
              <ShipmentsPage
                user={user}
                onSelect={setSelected}
                onError={onError}
              />
            ))}
          {page === "vehicles" && user.role === "OPERATOR" && (
            <VehiclesPage onError={onError} />
          )}{" "}
          {page === "accounts" && user.role === "OPERATOR" && (
            <AccountsPage onError={onError} />
          )}{" "}
          {page === "reports" && user.role === "OPERATOR" && (
            <ReportsPage onError={onError} />
          )}
        </main>
      </div>
    </div>
  );
}
