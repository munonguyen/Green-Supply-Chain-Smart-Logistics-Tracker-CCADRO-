import React from 'react';
import { X } from 'lucide-react';
import { fmt, status } from '../energyModel';
export default function EnergyReviewDialog({
  review,
  setReview,
  reviewReference,
  setReviewReference,
  busy,
  reviewSave
}) {
  if (!review) return null;
  return (
    <div className="energy-modal-backdrop">
      <section
        className="energy-review"
        role="dialog"
        aria-modal="true"
        aria-label="Thẩm định phép đo"
      >
        <header>
          <h2>Đối chiếu bằng chứng tiêu thụ</h2>
          <button
            className="btn btn-ghost"
            aria-label="Đóng thẩm định"
            onClick={() => setReview(null)}
          >
            <X />
          </button>
        </header>
        <p>
          Người nộp: <strong>{review.submitted_by}</strong> · {status[review.status]}
        </p>
        <p>
          <strong>Nguồn bằng chứng:</strong> {review.evidence_reference}
        </p>
        <dl>
          <div>
            <dt>Nhiên liệu khai báo</dt>
            <dd>{fmt(review.actual_main_liters, ' lít')}</dd>
          </div>
          <div>
            <dt>Chỉ số đầu / cuối</dt>
            <dd>
              {fmt(
                (typeof review.measurement_json === 'string'
                  ? JSON.parse(review.measurement_json)
                  : review.measurement_json
                )?.counterOrTankStart
              )}{' '}
              /{' '}
              {fmt(
                (typeof review.measurement_json === 'string'
                  ? JSON.parse(review.measurement_json)
                  : review.measurement_json
                )?.counterOrTankEnd
              )}
            </dd>
          </div>
          <div>
            <dt>Khoảng đo UTC</dt>
            <dd>
              {review.measured_from} → {review.measured_to}
            </dd>
          </div>
        </dl>
        <p>
          Tải trọng đối chiếu: {fmt(review.payload_kg, ' kg')} ·{' '}
          {(typeof review.measurement_json === 'string'
            ? JSON.parse(review.measurement_json)
            : review.measurement_json
          )?.payloadEvidenceReference || 'Chưa có phiếu cân'}
        </p>
        <details>
          <summary>Các đoạn chạy/chờ và điều kiện vận hành</summary>
          <pre>
            {JSON.stringify(
              typeof review.conditions_json === 'string'
                ? JSON.parse(review.conditions_json)
                : review.conditions_json,
              null,
              2
            )}
          </pre>
        </details>
        <p>
          Kiểm tra nguồn gốc bản ghi, reset bộ đếm, nạp/xuất bồn và độ phủ thời gian. Phê duyệt
          không phải chứng nhận cảm biến CO₂.
        </p>
        <label>
          Căn cứ quyết định
          <textarea
            value={reviewReference}
            minLength={10}
            maxLength={2000}
            onChange={(e) => setReviewReference(e.target.value)}
          />
        </label>
        <div className="energy-review-actions">
          <button
            className="btn btn-secondary"
            disabled={busy || reviewReference.trim().length < 10}
            onClick={() => reviewSave(false)}
          >
            Từ chối
          </button>
          <button
            className="btn btn-primary"
            disabled={busy || reviewReference.trim().length < 10}
            onClick={() => reviewSave(true)}
          >
            Phê duyệt sau đối chiếu
          </button>
        </div>
      </section>
    </div>
  );
}
