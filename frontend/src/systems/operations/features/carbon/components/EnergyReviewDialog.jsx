import React, { useEffect, useRef } from 'react';
import { X, FileCheck2 } from 'lucide-react';
import { fmt, status, UNITS } from '../energyModel';
const parse = (value) => (typeof value === 'string' ? JSON.parse(value) : value);
const utc = (value) => {
  const date = value ? new Date(value) : null;
  return date && Number.isFinite(date.getTime())
    ? new Intl.DateTimeFormat('vi-VN', {
        dateStyle: 'short',
        timeStyle: 'medium',
        timeZone: 'UTC'
      }).format(date)
    : '—';
};
export default function EnergyReviewDialog({
  review,
  setReview,
  reviewReference,
  setReviewReference,
  busy,
  reviewSave
}) {
  const dialog = useRef(null);
  const pending = useRef(busy);
  pending.current = busy;
  useEffect(() => {
    if (!review) return undefined;
    const previous = document.activeElement;
    const overflow = document.body.style.overflow;
    document.body.style.overflow = 'hidden';
    const controls = () =>
      Array.from(
        dialog.current?.querySelectorAll(
          'button:not([disabled]),textarea:not([disabled]),input:not([disabled]),select:not([disabled]),a[href],summary'
        ) || []
      );
    controls()[0]?.focus();
    const keydown = (event) => {
      if (event.key === 'Escape' && !pending.current) {
        event.preventDefault();
        setReview(null);
      }
      if (event.key !== 'Tab') return;
      const items = controls();
      const first = items[0],
        last = items[items.length - 1];
      if (event.shiftKey && document.activeElement === first) {
        event.preventDefault();
        last?.focus();
      } else if (!event.shiftKey && document.activeElement === last) {
        event.preventDefault();
        first?.focus();
      }
    };
    const element = dialog.current;
    element?.addEventListener('keydown', keydown);
    return () => {
      element?.removeEventListener('keydown', keydown);
      document.body.style.overflow = overflow;
      previous?.focus();
    };
  }, [review, setReview]);
  if (!review) return null;
  let measurement = {},
    segments = [],
    sourceError = '';
  try {
    measurement = parse(review.measurement_json) || {};
    segments = parse(review.conditions_json) || [];
    if (!Array.isArray(segments)) throw new Error();
  } catch {
    sourceError = 'Không đọc được bằng chứng gốc. Tải lại hồ sơ trước khi quyết định.';
  }
  const disabled = busy || Boolean(sourceError) || reviewReference.trim().length < 10;
  return (
    <div className="energy-modal-backdrop">
      <section
        ref={dialog}
        className="energy-review"
        role="dialog"
        aria-modal="true"
        aria-label="Thẩm định phép đo"
        aria-busy={busy}
      >
        <header>
          <div>
            <span className="energy-eyebrow">
              <FileCheck2 size={15} /> THẨM ĐỊNH ĐỘC LẬP
            </span>
            <h2>Đối chiếu bằng chứng tiêu thụ</h2>
          </div>
          <button
            type="button"
            className="btn btn-ghost"
            aria-label="Đóng thẩm định"
            disabled={busy}
            onClick={() => setReview(null)}
          >
            <X size={19} />
          </button>
        </header>
        <div className="energy-review-identity">
          <span>
            Người nộp <strong>{review.submitted_by}</strong>
          </span>
          <span className="energy-status" data-status={review.status}>
            {status[review.status] || review.status}
          </span>
        </div>
        {sourceError && (
          <p role="alert" className="energy-alert">
            {sourceError}
          </p>
        )}
        <div className="energy-review-evidence">
          <small>NGUỒN ĐỐI CHIẾU</small>
          <p>{review.evidence_reference}</p>
        </div>
        <dl>
          <div>
            <dt>Nhiên liệu khai báo</dt>
            <dd>
              <strong>{fmt(review.actual_main_liters, ' lít')}</strong>
            </dd>
          </div>
          <div>
            <dt>Phương pháp</dt>
            <dd>
              {review.method === 'TANK_BALANCE' ? 'Cân bằng tồn bồn' : 'Bộ đếm tiêu thụ CAN/OBD'}
            </dd>
          </div>
          <div>
            <dt>Chỉ số đầu / cuối</dt>
            <dd>
              {fmt(measurement.counterOrTankStart, ' lít')} /{' '}
              {fmt(measurement.counterOrTankEnd, ' lít')}
            </dd>
          </div>
          {review.method === 'TANK_BALANCE' && (
            <>
              <div>
                <dt>Nạp thêm</dt>
                <dd>{fmt(measurement.refueledLiters, ' lít')}</dd>
              </div>
              <div>
                <dt>Xuất / chuyển không đốt</dt>
                <dd>{fmt(measurement.removedLiters, ' lít')}</dd>
              </div>
            </>
          )}
          <div>
            <dt>Khoảng đo UTC</dt>
            <dd>
              {utc(review.measured_from)}
              <br />→ {utc(review.measured_to)}
            </dd>
          </div>
          <div>
            <dt>Tải trọng đối chiếu</dt>
            <dd>
              {fmt(review.payload_kg, ' kg')}
              <small>{measurement.payloadEvidenceReference || 'Chưa có phiếu cân'}</small>
            </dd>
          </div>
        </dl>
        <details className="energy-review-segments">
          <summary>Các đoạn chạy/chờ và điều kiện vận hành</summary>
          <div className="energy-table-scroll">
            <table>
              <caption>Điều kiện được nộp cùng phép đo</caption>
              <thead>
                <tr>
                  <th>Đoạn</th>
                  <th>Cự ly</th>
                  <th>Chạy</th>
                  <th>Chờ nổ máy</th>
                  <th>Tắt máy</th>
                  <th>Đề-pa</th>
                  <th>Dốc</th>
                  <th>Gió dọc tuyến</th>
                  <th>Phụ trợ</th>
                </tr>
              </thead>
              <tbody>
                {segments.map((row, index) => (
                  <tr key={index}>
                    <td>{index + 1}</td>
                    <td>{fmt(row.distanceMeters / UNITS.metersPerKilometre, ' km')}</td>
                    <td>{fmt(row.movingSeconds / UNITS.secondsPerMinute, ' phút')}</td>
                    <td>{fmt(row.idleEngineOnSeconds / UNITS.secondsPerMinute, ' phút')}</td>
                    <td>{fmt(row.engineOffSeconds / UNITS.secondsPerMinute, ' phút')}</td>
                    <td>{fmt(row.stopStartCount)}</td>
                    <td>{fmt(row.gradePercent, ' %')}</td>
                    <td>{fmt(row.headwindMetersPerSecond, ' m/s')}</td>
                    <td>{row.auxiliaryOn ? 'Có' : 'Không'}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
          {!segments.length && <p>Chưa có các đoạn vận hành để đối chiếu.</p>}
        </details>
        <p className="energy-review-guidance">
          Kiểm tra nguồn gốc bản ghi, reset bộ đếm, nạp/xuất bồn và độ phủ thời gian. Phê duyệt
          không phải chứng nhận cảm biến CO₂.
        </p>
        <label>
          Căn cứ quyết định
          <textarea
            value={reviewReference}
            minLength={10}
            maxLength={2000}
            disabled={busy}
            onChange={(event) => setReviewReference(event.target.value)}
            placeholder="Nguồn đã kiểm tra và căn cứ chấp nhận hoặc từ chối"
          />
        </label>
        <div className="energy-review-actions">
          <button
            type="button"
            className="btn btn-secondary"
            disabled={disabled}
            onClick={() => reviewSave(false)}
          >
            Từ chối
          </button>
          <button
            type="button"
            className="btn btn-primary"
            disabled={disabled}
            onClick={() => reviewSave(true)}
          >
            Phê duyệt sau đối chiếu
          </button>
        </div>
      </section>
    </div>
  );
}
