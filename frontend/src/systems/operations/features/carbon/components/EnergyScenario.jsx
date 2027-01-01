import React from 'react';
import { Gauge, Flame } from 'lucide-react';
import SegmentEditor from './SegmentEditor';
import { fmt, status } from '../energyModel';

export default function EnergyScenario({
  profilePicker,
  calculate,
  payloadTons,
  setPayloadTons,
  setEstimate,
  segments,
  setSegments,
  busy,
  selected,
  estimate
}) {
  return (
    <section className="energy-panel">
      <header>
        <div>
          <h2>Chạy thử điều kiện vận hành</h2>
          <p>Kịch bản tính toán không ghi thành dữ liệu đo và không xác nhận độ chính xác.</p>
        </div>
        <Flame size={24} />
      </header>
      <div className="energy-scenario-layout">
        <form onSubmit={calculate}>
          {profilePicker}
          <label>
            Khối lượng hàng (tấn)
            <input
              aria-label="Khối lượng hàng (tấn)"
              type="number"
              min="0"
              step="any"
              value={payloadTons}
              onChange={(e) => {
                setPayloadTons(e.target.value);
                setEstimate(null);
              }}
              required
            />
          </label>
          <SegmentEditor
            rows={segments}
            onChange={(rows) => {
              setSegments(rows);
              setEstimate(null);
            }}
          />
          <button type="submit" className="btn btn-primary" disabled={busy || !selected}>
            <Gauge size={16} />
            Tính kịch bản
          </button>
        </form>
        <aside className="energy-scenario-aside">
          {estimate ? (
            <div className="energy-result" aria-label="Kết quả kịch bản">
              <div className="energy-validation-grid">
                <div>
                  <small>Động cơ chính</small>
                  <strong>{fmt(estimate.mainEngineLiters, ' lít')}</strong>
                </div>
                <div>
                  <small>Máy lạnh/phụ trợ</small>
                  <strong>{fmt(estimate.auxiliaryLiters, ' lít')}</strong>
                </div>
                <div>
                  <small>CO₂ TTW ước tính</small>
                  <strong>{fmt(estimate.ttwCo2Kg, ' kg')}</strong>
                </div>
              </div>
              <h3>Nhiên liệu gốc theo thành phần</h3>
              <dl>
                {[
                  ['Chạy có tải / cản gió / dốc / đề-pa', 'tractionLiters'],
                  ['Tiêu hao nền khi chạy', 'noLoadMovingLiters'],
                  ['Nổ máy chờ', 'idlingLiters'],
                  ['Khởi động lạnh', 'coldStartLiters']
                ].map(([label, key]) => (
                  <div key={key}>
                    <dt>{label}</dt>
                    <dd>{fmt(estimate.base?.[key], ' lít')}</dd>
                  </div>
                ))}
              </dl>
              <p>
                Hệ số hiệu chỉnh động cơ chính: {fmt(estimate.correctionFactor)} ·{' '}
                {status[estimate.validation?.status] || 'Chưa kiểm chứng'}.
              </p>
              {estimate.base?.assumptions?.some((s) => s.includes('UNKNOWN')) && (
                <p className="energy-alert">
                  Thiếu dữ liệu dốc/gió/đề-pa ở ít nhất một đoạn; kết quả đang dùng giả định được
                  công bố, không phải đo thực tế đầy đủ.
                </p>
              )}
            </div>
          ) : (
            <div className="energy-result energy-result-empty">
              <Gauge size={30} />
              <span className="energy-eyebrow">DỰ BÁO THEO ĐIỀU KIỆN</span>
              <h3>Xem từng lít nhiên liệu đến từ đâu</h3>
              <p>
                Chọn hồ sơ xe, nhập tải trọng và điều kiện trên đường để xem mức tiêu thụ và CO₂ ước
                tính.
              </p>
              <small>Kết quả kịch bản được giữ riêng với phép đo sau chuyến.</small>
            </div>
          )}
        </aside>
      </div>
    </section>
  );
}
