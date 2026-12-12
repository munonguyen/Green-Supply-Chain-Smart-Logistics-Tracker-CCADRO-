import React, { useState } from "react";
import { api } from "../api";
import { date, number, fuelStatuses } from "../labels";
export default function FuelReview({ entries, canReview, onSaved, onError }) {
  const [note, setNote] = useState("");
  const [busy, setBusy] = useState(false);
  const latest = entries[0];
  async function review(approve) {
    setBusy(true);
    onError(null);
    try {
      await api.reviewFuel(latest.id, { approve, note });
      setNote("");
      await onSaved();
    } catch (e) {
      onError(e);
    } finally {
      setBusy(false);
    }
  }
  if (!latest)
    return (
      <section className="panel">
        <h2>Nhiên liệu</h2>
        <p>
          Chưa có bản khai. Chuyến đã hoàn tất vẫn có thể bổ sung nhiên liệu
          sau.
        </p>
      </section>
    );
  return (
    <section className="panel">
      <h2>Nhiên liệu · bản {latest.revision}</h2>
      <p>
        {fuelStatuses[latest.status]} · {latest.submittedBy} ·{" "}
        {date(latest.submittedAt)}
      </p>
      <dl className="stats">
        <div>
          <dt>Tồn đầu</dt>
          <dd>{number(latest.openingLiters, " L")}</dd>
        </div>
        <div>
          <dt>Nạp vào</dt>
          <dd>{number(latest.refilledLiters, " L")}</dd>
        </div>
        <div>
          <dt>Tồn cuối</dt>
          <dd>{number(latest.closingLiters, " L")}</dd>
        </div>
        <div>
          <dt>Tháo ra</dt>
          <dd>{number(latest.removedLiters, " L")}</dd>
        </div>
        <div>
          <dt>Tiêu thụ</dt>
          <dd>{number(latest.consumedLiters, " L")}</dd>
        </div>
      </dl>
      <p>
        <strong>Căn cứ:</strong> {latest.evidenceReference}
      </p>
      {canReview && latest.status === "SUBMITTED" && (
        <div className="review-box">
          <label>
            Ghi chú đối chiếu độc lập
            <input
              value={note}
              onChange={(e) => setNote(e.target.value)}
              minLength={5}
              maxLength={500}
            />
          </label>
          <div className="actions">
            <button
              className="primary"
              disabled={busy || note.trim().length < 5}
              onClick={() => review(true)}
            >
              Duyệt nhiên liệu
            </button>
            <button
              disabled={busy || note.trim().length < 5}
              onClick={() => review(false)}
            >
              Từ chối
            </button>
          </div>
        </div>
      )}
      {latest.reviewedBy && (
        <p className="muted">
          {latest.reviewedBy} · {date(latest.reviewedAt)} · {latest.reviewNote}
        </p>
      )}
      {entries.length > 1 && (
        <details>
          <summary>Lịch sử {entries.length} bản khai</summary>
          <ul>
            {entries.map((e) => (
              <li key={e.id}>
                Bản {e.revision} · {fuelStatuses[e.status]} ·{" "}
                {number(e.consumedLiters, " L")} · {date(e.submittedAt)}
              </li>
            ))}
          </ul>
        </details>
      )}
    </section>
  );
}
