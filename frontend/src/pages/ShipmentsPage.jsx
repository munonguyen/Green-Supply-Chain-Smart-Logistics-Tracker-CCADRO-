import React, { useEffect, useState, useCallback } from "react";
import { api } from "../api";
import { statuses, number, date } from "../labels";
export default function ShipmentsPage({ user, onSelect, onError }) {
  const [page, setPage] = useState(0);
  const [status, setStatus] = useState("");
  const [data, setData] = useState(null);
  const [busy, setBusy] = useState(false);
  const [creating, setCreating] = useState(false);
  const load = useCallback(
    () => api.shipments(page, status).then(setData),
    [page, status],
  );
  useEffect(() => {
    let active = true;
    api
      .shipments(page, status)
      .then((value) => {
        if (active) setData(value);
      })
      .catch((e) => {
        if (active) onError(e);
      });
    return () => {
      active = false;
    };
  }, [page, status, onError]);
  async function create(event) {
    event.preventDefault();
    setBusy(true);
    onError(null);
    const form = new FormData(event.currentTarget);
    try {
      const row = await api.createShipment({
        origin: form.get("origin").trim(),
        destination: form.get("destination").trim(),
        cargoWeightTons: Number(form.get("cargoWeightTons")),
      });
      setCreating(false);
      onSelect(row.id);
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
          <p className="eyebrow">VẬN CHUYỂN</p>
          <h1>
            {user.role === "DRIVER"
              ? "Chuyến được giao"
              : user.role === "CUSTOMER"
                ? "Đơn của tôi"
                : "Đơn vận chuyển"}
          </h1>
          <p>
            {data
              ? `${data.totalElements} đơn phù hợp bộ lọc`
              : "Đang tải dữ liệu…"}
          </p>
        </div>
        {user.role === "CUSTOMER" && (
          <button className="primary" onClick={() => setCreating(!creating)}>
            + Tạo đơn
          </button>
        )}
      </div>
      {creating && (
        <section className="panel">
          <h2>Đơn vận chuyển mới</h2>
          <form onSubmit={create} className="form-grid">
            <label>
              Nơi nhận hàng
              <input name="origin" maxLength={200} required />
            </label>
            <label>
              Nơi giao hàng
              <input name="destination" maxLength={200} required />
            </label>
            <label>
              Khối lượng (tấn)
              <input
                name="cargoWeightTons"
                type="number"
                min="0.01"
                max="100"
                step="0.01"
                required
              />
            </label>
            <div className="actions">
              <button className="primary" disabled={busy}>
                Tạo đơn
              </button>
              <button type="button" onClick={() => setCreating(false)}>
                Đóng
              </button>
            </div>
          </form>
        </section>
      )}
      <section className="panel">
        <div className="toolbar">
          <label>
            Lọc trạng thái
            <select
              value={status}
              onChange={(e) => {
                setPage(0);
                setStatus(e.target.value);
              }}
            >
              <option value="">Tất cả</option>
              {Object.entries(statuses).map(([id, name]) => (
                <option key={id} value={id}>
                  {name}
                </option>
              ))}
            </select>
          </label>
          <button onClick={() => load().catch(onError)}>Tải lại</button>
        </div>
        <div className="table-scroll">
          <table>
            <thead>
              <tr>
                <th>Mã đơn</th>
                <th>Hành trình</th>
                <th>Khối lượng</th>
                <th>Xe / tài xế</th>
                <th>Trạng thái</th>
                <th>Ngày tạo</th>
              </tr>
            </thead>
            <tbody>
              {data?.items.map((row) => (
                <tr key={row.id}>
                  <td>
                    <button
                      className="text-button"
                      onClick={() => onSelect(row.id)}
                    >
                      #{row.id}
                    </button>
                  </td>
                  <td>
                    <strong>{row.origin}</strong>
                    <span className="cell-sub">→ {row.destination}</span>
                  </td>
                  <td>{number(row.cargoWeightTons, " tấn")}</td>
                  <td>
                    {row.plateNumber || "Chưa phân công"}
                    <span className="cell-sub">{row.driverName || "—"}</span>
                  </td>
                  <td>
                    <span className={"status " + row.status.toLowerCase()}>
                      {statuses[row.status]}
                    </span>
                  </td>
                  <td>{date(row.createdAt)}</td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
        {data && !data.items.length && (
          <p className="empty">Chưa có đơn ở trạng thái này.</p>
        )}
        <div className="pagination">
          <button disabled={page === 0} onClick={() => setPage((p) => p - 1)}>
            Trước
          </button>
          <span>
            Trang {page + 1} / {Math.max(1, data?.totalPages || 0)}
          </span>
          <button
            disabled={!data || page + 1 >= data.totalPages}
            onClick={() => setPage((p) => p + 1)}
          >
            Sau
          </button>
        </div>
      </section>
    </>
  );
}
