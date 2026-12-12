import React, { useCallback, useEffect, useState } from "react";
import { api } from "../api";
import { number } from "../labels";
const empty = { plateNumber: "", maxPayloadTons: "", active: true };
export default function VehiclesPage({ onError }) {
  const [rows, setRows] = useState([]);
  const [form, setForm] = useState(empty);
  const [editing, setEditing] = useState(null);
  const [busy, setBusy] = useState(false);
  const [notice, setNotice] = useState("");
  const load = useCallback(() => api.vehicles().then(setRows), []);
  useEffect(() => {
    load().catch(onError);
  }, [load, onError]);
  async function save(event) {
    event.preventDefault();
    setBusy(true);
    setNotice("");
    onError(null);
    try {
      await api.saveVehicle(
        { ...form, maxPayloadTons: Number(form.maxPayloadTons) },
        editing,
      );
      setEditing(null);
      setForm(empty);
      await load();
      setNotice("Đã lưu thông tin xe.");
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
          <p className="eyebrow">NGUỒN LỰC</p>
          <h1>Đội xe</h1>
          <p>
            Xe tải diesel, vận chuyển hàng khô. Trạng thái còn trống được tính
            từ các chuyến đang mở.
          </p>
        </div>
      </div>
      {notice && (
        <p className="notice" role="status">
          {notice}
        </p>
      )}
      <div className="detail-grid">
        <section className="panel">
          <h2>{editing ? "Sửa xe #" + editing : "Thêm xe"}</h2>
          <form onSubmit={save}>
            <label>
              Biển số
              <input
                value={form.plateNumber}
                onChange={(e) =>
                  setForm((v) => ({ ...v, plateNumber: e.target.value }))
                }
                maxLength={20}
                required
              />
            </label>
            <label>
              Sức chở (tấn)
              <input
                type="number"
                min="0.01"
                max="100"
                step="0.01"
                value={form.maxPayloadTons}
                onChange={(e) =>
                  setForm((v) => ({ ...v, maxPayloadTons: e.target.value }))
                }
                required
              />
            </label>
            <label className="check">
              <input
                type="checkbox"
                checked={form.active}
                onChange={(e) =>
                  setForm((v) => ({ ...v, active: e.target.checked }))
                }
              />
              Đang sử dụng
            </label>
            <div className="actions">
              <button className="primary" disabled={busy}>
                Lưu xe
              </button>
              {editing && (
                <button
                  type="button"
                  onClick={() => {
                    setEditing(null);
                    setForm(empty);
                  }}
                >
                  Hủy sửa
                </button>
              )}
            </div>
          </form>
        </section>
        <section className="panel">
          <h2>Danh sách xe</h2>
          <div className="table-scroll">
            <table>
              <thead>
                <tr>
                  <th>Biển số</th>
                  <th>Sức chở</th>
                  <th>Trạng thái</th>
                  <th></th>
                </tr>
              </thead>
              <tbody>
                {rows.map((v) => (
                  <tr key={v.id}>
                    <td>
                      <strong>{v.plateNumber}</strong>
                    </td>
                    <td>{number(v.maxPayloadTons, " tấn")}</td>
                    <td>
                      {!v.active
                        ? "Ngừng sử dụng"
                        : v.available
                          ? "Còn trống"
                          : "Có chuyến đang mở"}
                    </td>
                    <td>
                      <button
                        disabled={!v.available && v.active}
                        onClick={() => {
                          setEditing(v.id);
                          setForm({
                            plateNumber: v.plateNumber,
                            maxPayloadTons: String(v.maxPayloadTons),
                            active: v.active,
                          });
                          setNotice("");
                        }}
                      >
                        Sửa
                      </button>
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
          {!rows.length && <p className="empty">Chưa có xe.</p>}
        </section>
      </div>
    </>
  );
}
