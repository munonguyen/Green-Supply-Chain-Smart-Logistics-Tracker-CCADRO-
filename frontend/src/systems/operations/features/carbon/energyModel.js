export const unwrap = (response) => response?.result ?? response;
export const fmt = (value, unit = '') =>
  value == null || !Number.isFinite(Number(value))
    ? '—'
    : `${Number(value).toLocaleString('vi-VN', { maximumFractionDigits: 2 })}${unit}`;
export const status = {
  STALE_LABEL_CORRECTION: 'Bằng chứng đã sửa; cần kiểm chứng lại',
  NOT_VALIDATED: 'Chưa kiểm chứng',
  INSUFFICIENT_DATA: 'Chưa đủ mẫu độc lập',
  HOLDOUT_WITHIN_10_PERCENT: 'Holdout đạt ngưỡng sai số 10%',
  HOLDOUT_WITHIN_1_PERCENT: 'Holdout đạt ngưỡng sai số 1%',
  TARGET_NOT_MET: 'Chưa đạt ngưỡng sai số',
  SUBMITTED: 'Chờ thẩm định',
  APPROVED: 'Đã thẩm định độc lập',
  REJECTED: 'Đã từ chối',
  SUPERSEDED: 'Đã được thay thế'
};
export const fields = [
  ['emptyMassKg', 'Khối lượng xe + container rỗng', 'kg'],
  ['maxGrossMassKg', 'Tổng trọng lượng cho phép', 'kg'],
  ['dragAreaM2', 'Diện tích cản khí động CdA', 'm²'],
  ['rollingResistance', 'Hệ số cản lăn', ''],
  ['engineEfficiency', 'Hiệu suất động cơ (0–1)', ''],
  ['drivetrainEfficiency', 'Hiệu suất truyền động (0–1)', ''],
  ['fuelEnergyMjPerLiter', 'Nhiệt trị nhiên liệu', 'MJ/lít'],
  ['movingNoLoadLitersPerHour', 'Tiêu hao nền khi chạy', 'lít/giờ'],
  ['idleLitersPerHour', 'Tiêu hao nổ máy chờ', 'lít/giờ'],
  ['coldStartExtraLiters', 'Tiêu hao tăng thêm khi khởi động lạnh', 'lít'],
  ['auxiliaryLitersPerHour', 'Máy lạnh/phụ trợ cùng nhiên liệu', 'lít/giờ'],
  ['heightMeters', 'Chiều cao tổ hợp', 'm'],
  ['widthMeters', 'Chiều rộng tổ hợp', 'm'],
  ['lengthMeters', 'Chiều dài tổ hợp', 'm']
];
export const newSegment = () => ({
  distanceKm: '',
  movingMinutes: '',
  idleMinutes: '',
  offMinutes: '',
  stopStartCount: '',
  gradePercent: '',
  headwindMetersPerSecond: '',
  coldStart: false,
  auxiliaryOn: false
});
export function segmentsPayload(rows) {
  return rows.map((r) => ({
    distanceMeters: Number(r.distanceKm) * 1000,
    movingSeconds: Number(r.movingMinutes) * 60,
    idleEngineOnSeconds: Number(r.idleMinutes) * 60,
    engineOffSeconds: Number(r.offMinutes) * 60,
    stopStartCount: r.stopStartCount === '' ? null : Number(r.stopStartCount),
    gradePercent: r.gradePercent === '' ? null : Number(r.gradePercent),
    headwindMetersPerSecond:
      r.headwindMetersPerSecond === '' ? null : Number(r.headwindMetersPerSecond),
    coldStart: r.coldStart,
    auxiliaryOn: r.auxiliaryOn
  }));
}
export function localDate(value) {
  if (!value) return '';
  const d = new Date(value);
  return new Date(d.getTime() - d.getTimezoneOffset() * 60000).toISOString().slice(0, 19);
}
