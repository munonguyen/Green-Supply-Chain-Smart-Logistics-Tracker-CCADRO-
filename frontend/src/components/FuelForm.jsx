import React, { useState } from "react";
import { api } from "../api";
import { number } from "../labels";
const labels = [
  ["openingLiters", "Tồn đầu (lít)"],
  ["refilledLiters", "Nạp vào (lít)"],
  ["closingLiters", "Tồn cuối (lít)"],
  ["removedLiters", "Tháo / chuyển ra (lít)"],
];
export default function FuelForm({ shipmentId, onSaved, onError }) {
  const [values, setValues] = useState({
    openingLiters: "",
    refilledLiters: "",
    closingLiters: "",
    removedLiters: "",
  });
  const [busy, setBusy] = useState(false);
  const complete = labels.every(([name]) => values[name] !== "");
  const consumed = complete
    ? Number(values.openingLiters) +
      Number(values.refilledLiters) -
      Number(values.closingLiters) -
      Number(values.removedLiters)
    : null;
  async function submit(event) {
    event.preventDefault();
    setBusy(true);
    onError(null);
    const form = new FormData(event.currentTarget);
    try {
      await api.submitFuel(shipmentId, {
        ...Object.fromEntries(
          labels.map(([name]) => [name, Number(values[name])]),
        ),
        evidenceReference: form.get("evidenceReference").trim(),
        wholeTripConfirmed: form.get("wholeTripConfirmed") === "on",
      });
      await onSaved();
    } catch (e) {
      onError(e);
    } finally {
      setBusy(false);
    }
  }
  return (
    <details className="panel">
      <summary>Khai báo nhiên liệu / gửi bản điều chỉnh</summary>
      <p>
        Nhập số liệu cả chu kỳ vừa hoàn tất. Lượng nạp vào bồn là một phần của
        cân bằng, không tự xem là lượng đã tiêu thụ.
      </p>
      <form onSubmit={submit} className="form-grid">
        <fieldset disabled={busy}>
          {labels.map(([name, label]) => (
            <label key={name}>
              {label}
              <input
                type="number"
                min="0"
                max="10000"
                step="0.001"
                value={values[name]}
                onChange={(e) =>
                  setValues((v) => ({ ...v, [name]: e.target.value }))
                }
                required
              />
            </label>
          ))}
          <p>
            <strong>
              Tiêu thụ:{" "}
              {consumed == null
                ? "Cần đủ bốn giá trị"
                : number(consumed, " lít")}
            </strong>
          </p>
          <label>
            Căn cứ đối chiếu
            <input
              name="evidenceReference"
              minLength={10}
              maxLength={500}
              placeholder="Mã phiếu / nhật ký đầu–cuối, nạp và tháo"
              required
            />
          </label>
          <label className="check">
            <input name="wholeTripConfirmed" type="checkbox" required />
            Đã đối chiếu toàn bộ chu kỳ, gồm chạy rỗng; không cộng lại phát thải
            theo km.
          </label>
          <p className="muted">
            Gửi bản mới sẽ tạm ẩn kết quả cũ khỏi báo cáo cho đến khi bản mới
            được duyệt.
          </p>
          <button
            className="primary"
            disabled={consumed == null || consumed <= 0 || busy}
          >
            Gửi để duyệt
          </button>
        </fieldset>
      </form>
    </details>
  );
}
