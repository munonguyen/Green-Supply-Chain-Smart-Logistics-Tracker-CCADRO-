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
  return rows.map((row) => ({
    distanceMeters: numberInput(row.distanceKm, 'quãng đường') * UNITS.metersPerKilometre,
    movingSeconds: numberInput(row.movingMinutes, 'thời gian chạy') * UNITS.secondsPerMinute,
    idleEngineOnSeconds: numberInput(row.idleMinutes, 'thời gian chờ') * UNITS.secondsPerMinute,
    engineOffSeconds: numberInput(row.offMinutes, 'thời gian tắt máy') * UNITS.secondsPerMinute,
    stopStartCount: optionalStopCount(row.stopStartCount),
    gradePercent: numberInput(row.gradePercent, 'độ dốc', true),
    headwindMetersPerSecond: numberInput(row.headwindMetersPerSecond, 'gió dọc tuyến', true),
    coldStart: row.coldStart,
    auxiliaryOn: row.auxiliaryOn
  }));
}
export function localDate(value) {
  if (!value) return '';
  const d = new Date(value);
  return new Date(d.getTime() - d.getTimezoneOffset() * 60000).toISOString().slice(0, 19);
}

export const UNITS = Object.freeze({
  kilogramsPerTonne: 1000,
  metersPerKilometre: 1000,
  secondsPerMinute: 60
});

export function isSameActor(left, right) {
  return (
    Boolean(left && right) && left.trim().toLocaleLowerCase() === right.trim().toLocaleLowerCase()
  );
}

function numberInput(value, label, optional = false) {
  if (value == null || String(value).trim() === '') {
    if (optional) return null;
    throw new Error(`Cần nhập ${label}.`);
  }
  const parsed = Number(value);
  if (!Number.isFinite(parsed)) throw new Error(`${label} phải là số hữu hạn.`);
  return parsed;
}

function optionalStopCount(value) {
  const count = numberInput(value, 'số lần đề-pa', true);
  if (count != null && !Number.isInteger(count)) throw new Error('Số lần đề-pa phải là số nguyên.');
  return count;
}

export function createScenarioRequest(profileId, payloadTons, rows) {
  return {
    profileId,
    payloadKg: numberInput(payloadTons, 'khối lượng hàng') * UNITS.kilogramsPerTonne,
    segments: segmentsPayload(rows)
  };
}

export function createProfileRequest(vehicle, parameters, evidenceReference, expectedRevision) {
  return {
    parameters: {
      fuelType: String(vehicle.fuelType).toUpperCase(),
      ...Object.fromEntries(
        fields.map(([key, label]) => [key, numberInput(parameters[key], label)])
      )
    },
    evidenceReference,
    expectedRevision
  };
}

export function createObservationRequest(tripId, profileId, measurement, rows) {
  const iso = (value, label) => {
    const date = value ? new Date(value) : null;
    if (!date || !Number.isFinite(date.getTime())) throw new Error(`Cần nhập ${label} hợp lệ.`);
    return date.toISOString();
  };
  return {
    tripId,
    profileId,
    measuredFrom: iso(measurement.from, 'thời điểm bắt đầu'),
    measuredTo: iso(measurement.to, 'thời điểm kết thúc'),
    method: measurement.method,
    counterOrTankStart: numberInput(measurement.start, 'chỉ số đầu'),
    counterOrTankEnd: numberInput(measurement.end, 'chỉ số cuối'),
    refueledLiters: numberInput(measurement.refueled, 'lượng nạp thêm'),
    removedLiters: numberInput(measurement.removed, 'lượng xuất chuyển'),
    actualPayloadKg: numberInput(measurement.actualPayloadKg, 'khối lượng đối chiếu', true),
    payloadEvidenceReference: measurement.payloadEvidenceReference,
    auxiliaryCounterStart: numberInput(measurement.auxStart, 'bộ đếm phụ trợ đầu', true),
    auxiliaryCounterEnd: numberInput(measurement.auxEnd, 'bộ đếm phụ trợ cuối', true),
    segments: segmentsPayload(rows),
    evidenceReference: measurement.reference
  };
}
