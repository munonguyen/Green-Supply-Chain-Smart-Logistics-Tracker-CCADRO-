import React from 'react';
import { fmt, status } from '../energyModel';
export function Metric({ icon: Icon, label, value, note }) {
  return (
    <article className="energy-metric">
      <div className="energy-metric-label">
        <span>{label}</span>
        <Icon size={18} />
      </div>
      <strong>{value}</strong>
      <small>{note}</small>
    </article>
  );
}
export function ValidationReport({ report }) {
  return (
    <div className="energy-validation">
      <span
        className={`energy-status ${report?.status?.startsWith('HOLDOUT_') ? 'is-reviewed' : ''}`}
      >
        {status[report?.status] || 'Chưa kiểm chứng'}
      </span>
      <div className="energy-validation-grid">
        <div>
          <small>Sai số tổng tương đối WAPE</small>
          <strong>{fmt(report?.wapePct, ' %')}</strong>
        </div>
        <div>
          <small>Độ lệch có dấu</small>
          <strong>{fmt(report?.signedBiasPct, ' %')}</strong>
        </div>
        <div>
          <small>Sai số tuyệt đối trung bình</small>
          <strong>{fmt(report?.maeLiters, ' lít')}</strong>
        </div>
        <div>
          <small>p95 sai số từng chuyến</small>
          <strong>{fmt(report?.p95AbsolutePercentageError, ' %')}</strong>
        </div>
      </div>
      <p>
        {fmt(report?.trainingTrips)} chuyến hiệu chỉnh · {fmt(report?.validationTrips)} chuyến kiểm
        chứng về sau. Không dùng chung chuyến cho cả hai tập.
      </p>
      {report?.minPayloadKg != null && (
        <p>
          Miền tải đã kiểm chứng: {fmt(report.minPayloadKg / 1000)}–
          {fmt(report.maxPayloadKg / 1000)} tấn · Tỷ lệ chờ nổ máy: {fmt(report.minIdleShare * 100)}
          –{fmt(report.maxIdleShare * 100)}%.
        </p>
      )}
      <small>
        Đây là sai số nhiên liệu trong tập kiểm chứng, chưa chứng minh CO₂ hoặc giao thông tương lai
        chính xác tương ứng.
      </small>
    </div>
  );
}
