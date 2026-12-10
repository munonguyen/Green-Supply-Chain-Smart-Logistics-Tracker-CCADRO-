import React, { useCallback, useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import {
  Activity,
  ArrowRight,
  CheckCircle2,
  ClipboardCheck,
  Flame,
  Fuel,
  Gauge,
  Leaf,
  Plus,
  RefreshCw,
  Scale,
  ShieldCheck,
  Truck,
  X
} from 'lucide-react';
import { api } from '../../../../services/api';
import { useAuth } from '../../../../context/AuthContext';
import { useRemoteList, useListPage } from '../../../../hooks/usePagedList';
import Pagination from '../../../../shared/components/pagination/Pagination';
import './energy-audit.css';

const unwrap = (response) => response?.result ?? response;
const fmt = (value, unit = '') =>
  value == null || !Number.isFinite(Number(value))
    ? '—'
    : `${Number(value).toLocaleString('vi-VN', { maximumFractionDigits: 2 })}${unit}`;
const status = {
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
const fields = [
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
const newSegment = () => ({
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
function segmentsPayload(rows) {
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
function localDate(value) {
  if (!value) return '';
  const d = new Date(value);
  return new Date(d.getTime() - d.getTimezoneOffset() * 60000).toISOString().slice(0, 19);
}
function SegmentEditor({ rows, onChange }) {
  const set = (i, key, value) =>
    onChange(rows.map((r, index) => (index === i ? { ...r, [key]: value } : r)));
  return (
    <div className="energy-segments">
      <header>
        <div>
          <h3>Điều kiện trên từng đoạn</h3>
          <p>
            Thời gian chạy, chờ nổ máy và tắt máy là các khoảng riêng. Để trống dốc/gió/đề-pa khi
            chưa biết; hệ thống sẽ ghi rõ giả định.
          </p>
        </div>
        <button
          type="button"
          className="btn btn-secondary"
          onClick={() => onChange([...rows, newSegment()])}
        >
          <Plus size={15} />
          Thêm đoạn
        </button>
      </header>
      {rows.map((r, i) => (
        <fieldset key={i}>
          <legend>Đoạn {i + 1}</legend>
          <div className="energy-fields">
            {[
              ['distanceKm', 'Quãng đường', 'km', true],
              ['movingMinutes', 'Đang chạy', 'phút', true],
              ['idleMinutes', 'Chờ nổ máy', 'phút', true],
              ['offMinutes', 'Tắt động cơ', 'phút', true],
              ['stopStartCount', 'Dừng rồi đề-pa', 'lần', false],
              ['gradePercent', 'Độ dốc có dấu', '%', false],
              ['headwindMetersPerSecond', 'Gió ngược (+) / xuôi (−)', 'm/s', false]
            ].map(([key, label, unit, required]) => (
              <label key={key}>
                {label}
                <span className="energy-unit-input">
                  <input
                    aria-label={`${label} đoạn ${i + 1}`}
                    type="number"
                    step="any"
                    min={
                      key === 'gradePercent' || key === 'headwindMetersPerSecond' ? undefined : 0
                    }
                    value={r[key]}
                    onChange={(e) => set(i, key, e.target.value)}
                    required={required}
                  />
                  <small>{unit}</small>
                </span>
              </label>
            ))}
          </div>
          <div className="energy-inline-checks">
            <label>
              <input
                type="checkbox"
                checked={r.coldStart}
                onChange={(e) => set(i, 'coldStart', e.target.checked)}
              />
              Khởi động lạnh ở đoạn này
            </label>
            <label>
              <input
                type="checkbox"
                checked={r.auxiliaryOn}
                onChange={(e) => set(i, 'auxiliaryOn', e.target.checked)}
              />
              Máy lạnh/phụ trợ hoạt động
            </label>
            {rows.length > 1 && (
              <button
                type="button"
                className="btn btn-ghost"
                onClick={() => onChange(rows.filter((_, index) => index !== i))}
              >
                Bỏ đoạn
              </button>
            )}
          </div>
        </fieldset>
      ))}
    </div>
  );
}
function Metric({ icon: Icon, label, value, note }) {
  return (
    <article className="energy-metric">
      <Icon size={20} />
      <span>{label}</span>
      <strong>{value}</strong>
      <small>{note}</small>
    </article>
  );
}
function ValidationReport({ report }) {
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

export default function CarbonAuditHub({ tripId: fixedTripId = null }) {
  const { user } = useAuth();
  const roleNames = [
    user?.role,
    ...(user?.roles || []).map((r) => (typeof r === 'string' ? r : r.name))
  ];
  const canAudit = roleNames.some((r) => ['ADMIN', 'ESG_AUDITOR'].includes(r));
  const [tab, setTab] = useState(fixedTripId ? 'measurements' : 'overview');
  const [overview, setOverview] = useState(null);
  const [error, setError] = useState('');
  const [notice, setNotice] = useState('');
  const [busy, setBusy] = useState(false);
  const profileRemote = useRemoteList('energyProfiles', {});
  const profileList = useListPage(profileRemote.items, profileRemote, []);
  const observationRemote = useRemoteList('energyObservations', { tripId: fixedTripId });
  const observations = useListPage(observationRemote.items, observationRemote, [fixedTripId]);
  const vehicleRemote = useRemoteList('vehicles', {}, { enabled: tab === 'profiles' });
  const vehicles = useListPage(vehicleRemote.items, vehicleRemote, []);
  const tripRemote = useRemoteList(
    'trips',
    { status: 'COMPLETED' },
    { enabled: tab === 'measurements' }
  );
  const trips = useListPage(tripRemote.items, tripRemote, []);
  const [selectedProfile, setSelectedProfile] = useState('');
  const selected = profileList.items.find((p) => p.id === selectedProfile) || profileList.items[0];
  const [vehicleId, setVehicleId] = useState('');
  const [parameters, setParameters] = useState({});
  const [evidence, setEvidence] = useState('');
  const [segments, setSegments] = useState([newSegment()]);
  const [payloadTons, setPayloadTons] = useState('');
  const [estimate, setEstimate] = useState(null);
  const [observedTrip, setObservedTrip] = useState(fixedTripId || '');
  const [measurement, setMeasurement] = useState({
    method: 'CAN_CONSUMED_COUNTER',
    start: '',
    end: '',
    refueled: '0',
    removed: '0',
    from: '',
    to: '',
    auxStart: '',
    auxEnd: '',
    actualPayloadKg: '',
    payloadEvidenceReference: '',
    reference: ''
  });
  const [review, setReview] = useState(null);
  const [reviewReference, setReviewReference] = useState('');
  const load = useCallback(
    () =>
      api
        .getEnergyOverview()
        .then((r) => {
          setOverview(unwrap(r));
        })
        .catch((e) => setError(e.message)),
    []
  );
  useEffect(() => {
    load();
  }, [load]);
  const run = async (action) => {
    setBusy(true);
    setError('');
    setNotice('');
    try {
      await action();
    } catch (e) {
      setError(e.message || 'Không hoàn tất yêu cầu.');
    } finally {
      setBusy(false);
    }
  };
  const refresh = () => {
    load();
    profileRemote.reload();
    observationRemote.reload();
  };
  const chooseVehicle = (id) => {
    setVehicleId(id);
    const saved = profileList.items.find((p) => p.vehicle_id === id);
    setParameters(saved?.parameters || {});
    setEvidence('');
  };
  const saveProfile = (e) => {
    e.preventDefault();
    run(async () => {
      const source = vehicles.items.find((v) => v.id === vehicleId);
      const existing = profileList.items.find((p) => p.vehicle_id === vehicleId);
      if (!source) throw new Error('Chọn xe trong trang danh sách đang hiển thị.');
      await api.saveEnergyProfile(vehicleId, {
        parameters: {
          fuelType: String(source.fuelType).toUpperCase(),
          ...Object.fromEntries(fields.map(([key]) => [key, Number(parameters[key])]))
        },
        evidenceReference: evidence,
        expectedRevision: existing?.revision ?? -1
      });
      setNotice(
        'Đã lưu phiên bản hồ sơ mới. Kết quả kiểm chứng của phiên bản cũ không tự áp dụng.'
      );
      refresh();
    });
  };
  const calculate = (e) => {
    e.preventDefault();
    run(async () => {
      if (!selected) throw new Error('Cần khai báo hồ sơ xe trước.');
      setEstimate(
        unwrap(
          await api.estimateEnergy({
            profileId: selected.id,
            payloadKg: Number(payloadTons) * 1000,
            segments: segmentsPayload(segments)
          })
        )
      );
    });
  };
  const chooseTrip = (id) => {
    setObservedTrip(id);
    const t = trips.items.find((x) => x.id === id);
    setMeasurement((m) => ({ ...m, from: localDate(t?.startTime), to: localDate(t?.endTime) }));
    const p = profileList.items.find((x) => x.vehicle_id === t?.vehicleId);
    if (p) setSelectedProfile(p.id);
  };
  const submit = (e) => {
    e.preventDefault();
    run(async () => {
      if (!selected || !observedTrip) throw new Error('Chọn chuyến hoàn tất và đúng hồ sơ xe.');
      await api.submitEnergyObservation({
        tripId: observedTrip,
        profileId: selected.id,
        measuredFrom: new Date(measurement.from).toISOString(),
        measuredTo: new Date(measurement.to).toISOString(),
        method: measurement.method,
        counterOrTankStart: Number(measurement.start),
        counterOrTankEnd: Number(measurement.end),
        refueledLiters: Number(measurement.refueled),
        removedLiters: Number(measurement.removed),
        actualPayloadKg:
          measurement.actualPayloadKg === '' ? null : Number(measurement.actualPayloadKg),
        payloadEvidenceReference: measurement.payloadEvidenceReference,
        auxiliaryCounterStart: measurement.auxStart === '' ? null : Number(measurement.auxStart),
        auxiliaryCounterEnd: measurement.auxEnd === '' ? null : Number(measurement.auxEnd),
        segments: segmentsPayload(segments),
        evidenceReference: measurement.reference
      });
      setNotice('Đã nhận phép đo. Chưa tính là số liệu được duyệt trước khi người khác thẩm định.');
      refresh();
    });
  };
  const openReview = (id) =>
    run(async () => {
      setReview(unwrap(await api.getEnergyObservation(id)));
      setReviewReference('');
    });
  const reviewSave = (approve) =>
    run(async () => {
      if (reviewReference.trim().length < 10)
        throw new Error('Ghi căn cứ đối chiếu ít nhất 10 ký tự.');
      await api.reviewEnergyObservation(review.id, { approve, evidenceReference: reviewReference });
      setReview(null);
      setNotice(
        approve
          ? 'Đã thẩm định phép đo; CO₂ TTW được tính từ nhiên liệu với hệ số có nguồn.'
          : 'Đã từ chối phép đo.'
      );
      refresh();
    });
  const validation = () =>
    run(async () => {
      if (!selected) throw new Error('Chọn hồ sơ xe trước.');
      const r = unwrap(await api.validateEnergyProfile(selected.id));
      setNotice(status[r.report?.status] || 'Đã lưu kết quả đối chiếu.');
      refresh();
    });
  const profilePicker = (
    <label>
      Hồ sơ xe
      <select
        aria-label="Hồ sơ xe"
        value={selected?.id || ''}
        onChange={(e) => {
          setSelectedProfile(e.target.value);
          setEstimate(null);
        }}
      >
        <option value="">Chưa có hồ sơ</option>
        {profileList.items.map((p) => (
          <option value={p.id} key={p.id}>
            {p.vehicle_code} · {p.plate_number} · phiên bản {p.revision + 1}
          </option>
        ))}
      </select>
    </label>
  );
  const observationField = (key, value) => setMeasurement((m) => ({ ...m, [key]: value }));
  return (
    <main className="page-body energy-page">
      <header className="energy-heading">
        <div>
          <span className="energy-eyebrow">
            <Leaf size={15} /> VERDANT / FUEL & CARBON EVIDENCE
          </span>
          <h1>Nhiên liệu & CO₂ có căn cứ</h1>
          <p>Phân biệt tiêu thụ được đối chiếu, dự báo và sai số đã kiểm chứng.</p>
        </div>
        <button className="btn btn-secondary" onClick={refresh} disabled={busy}>
          <RefreshCw size={16} />
          Cập nhật
        </button>
      </header>
      {fixedTripId && (
        <p>
          <Link to="/operations/carbon">Tất cả phép đo</Link> · Chuyến <code>{fixedTripId}</code>
        </p>
      )}
      {error && (
        <div role="alert" className="energy-alert">
          {error}
        </div>
      )}
      {notice && (
        <div role="status" className="energy-notice">
          {notice}
        </div>
      )}
      <div className="energy-boundary">
        <ShieldCheck size={20} />
        <p>
          <strong>Mục tiêu sai số 1–10% cần dữ liệu thật để kiểm chứng.</strong> CO₂ được tính từ
          nhiên liệu và hệ số có nguồn, chưa phải cảm biến khí thải. TTW không gồm khai thác/sản
          xuất nhiên liệu; không tự nhận chứng nhận ISO/GLEC.
        </p>
      </div>
      <section className="energy-metrics">
        <Metric
          icon={Truck}
          label="Hồ sơ xe"
          value={fmt(overview?.profileCount)}
          note="Phiên bản kỹ thuật có căn cứ"
        />
        <Metric
          icon={ClipboardCheck}
          label="Phép đo được duyệt"
          value={fmt(overview?.observations?.approved)}
          note="Thẩm định bởi người khác"
        />
        <Metric
          icon={Scale}
          label="Chờ thẩm định"
          value={fmt(overview?.observations?.awaiting_review)}
          note="Chưa dùng để hiệu chỉnh"
        />
        <Metric
          icon={Activity}
          label="Tối thiểu mỗi tập kiểm chứng"
          value={fmt(overview?.minimumValidationTrips, ' chuyến')}
          note="Chia theo thời gian; giữ 30% chuyến về sau"
        />
      </section>
      <nav className="energy-tabs" aria-label="Năng lượng và kiểm chứng">
        {[
          ['overview', 'Bằng chứng & sai số'],
          ['scenario', 'Kịch bản tiêu thụ'],
          ['profiles', 'Hồ sơ xe'],
          ['measurements', 'Phép đo theo chuyến']
        ].map(([key, label]) => (
          <button
            type="button"
            className={tab === key ? 'is-active' : ''}
            aria-pressed={tab === key}
            key={key}
            onClick={() => setTab(key)}
          >
            {label}
          </button>
        ))}
      </nav>
      {tab === 'overview' && (
        <section className="energy-panel">
          <header>
            <div>
              <h2>Đo → thẩm định → hiệu chỉnh → kiểm chứng</h2>
              <p>
                Các chuyến về sau chỉ dùng kiểm chứng. Hồ sơ phải được tạo trước chuyến để mẫu được
                tính vào việc đánh giá mô hình.
              </p>
            </div>
            <CheckCircle2 size={24} />
          </header>
          <div className="energy-workflow">
            {[
              'Bộ đếm CAN / cân bằng bồn',
              'Thẩm định độc lập',
              'Hiệu chỉnh từ chuyến cũ',
              'Đối chiếu chuyến về sau'
            ].map((label, i) => (
              <div key={label}>
                <span>0{i + 1}</span>
                <strong>{label}</strong>
                {i < 3 && <ArrowRight size={15} />}
              </div>
            ))}
          </div>
          {profileList.items.length ? (
            <>
              {profilePicker}
              <ValidationReport report={selected?.validation} />
              {canAudit && (
                <button
                  className="btn btn-primary"
                  disabled={busy || !selected}
                  onClick={validation}
                >
                  <Scale size={16} />
                  Kiểm chứng hồ sơ đang chọn
                </button>
              )}
            </>
          ) : (
            <div className="energy-empty">
              <Gauge size={30} />
              <h3>Chưa có mô hình xe được kiểm chứng</h3>
              <p>
                Bắt đầu từ hồ sơ kỹ thuật của xe và dữ liệu tiêu thụ thực tế. Không điền kết quả mẫu
                vào số liệu vận hành.
              </p>
              <button className="btn btn-primary" onClick={() => setTab('profiles')}>
                Khai báo hồ sơ xe
              </button>
            </div>
          )}
          <Pagination {...profileList} label="hồ sơ năng lượng" />
          <aside className="energy-source">
            <strong>Hệ số CO₂ tại ống xả</strong>
            <p>{overview?.factorVersion || 'Chưa tải được nguồn hệ số'}</p>
            {overview?.factorSource && (
              <a href={overview.factorSource} target="_blank" rel="noreferrer">
                Xem bảng hệ số EPA
              </a>
            )}
            <p>
              Hóa đơn đổ dầu cho biết lượng mua. Để xác định lượng đã đốt, cần bộ đếm tiêu thụ hoặc
              tồn đầu + nạp − tồn cuối − xuất chuyển.
            </p>
          </aside>
        </section>
      )}
      {tab === 'profiles' && (
        <section className="energy-panel">
          <header>
            <div>
              <h2>Hồ sơ kỹ thuật theo xe</h2>
              <p>
                Nhập từ OEM, thử nghiệm hoặc nguồn đối chiếu. Mỗi lần sửa tạo một phiên bản riêng và
                cần kiểm chứng lại.
              </p>
            </div>
            <Truck size={24} />
          </header>
          {profilePicker}
          <Pagination {...profileList} label="hồ sơ năng lượng" />
          {canAudit ? (
            <form onSubmit={saveProfile}>
              <label>
                Xe cần khai báo
                <select
                  aria-label="Xe cần khai báo"
                  value={vehicleId}
                  required
                  onChange={(e) => chooseVehicle(e.target.value)}
                >
                  <option value="">Chọn xe</option>
                  {vehicles.items.map((v) => (
                    <option key={v.id} value={v.id}>
                      {v.vehicleCode} · {v.plateNumber} · {v.fuelType}
                    </option>
                  ))}
                </select>
              </label>
              <Pagination {...vehicles} label="xe có thể khai báo" />
              <div className="energy-fields">
                {fields.map(([key, label, unit]) => (
                  <label key={key}>
                    {label}
                    <span className="energy-unit-input">
                      <input
                        aria-label={label}
                        type="number"
                        step="any"
                        min="0"
                        value={parameters[key] ?? ''}
                        required
                        onChange={(e) => setParameters((p) => ({ ...p, [key]: e.target.value }))}
                      />
                      <small>{unit}</small>
                    </span>
                  </label>
                ))}
              </div>
              <label>
                Căn cứ hồ sơ / nguồn định mức
                <textarea
                  value={evidence}
                  onChange={(e) => setEvidence(e.target.value)}
                  minLength={10}
                  maxLength={2000}
                  required
                  placeholder="Tài liệu OEM, mã biên bản thử xe, ngày kiểm định…"
                />
              </label>
              <button className="btn btn-primary" disabled={busy || !vehicleId}>
                Lưu phiên bản hồ sơ
              </button>
            </form>
          ) : (
            <p className="energy-empty">
              Quản trị viên hoặc kiểm toán phát thải quản lý phiên bản hồ sơ.
            </p>
          )}
        </section>
      )}
      {tab === 'scenario' && (
        <section className="energy-panel">
          <header>
            <div>
              <h2>Chạy thử điều kiện vận hành</h2>
              <p>Kịch bản tính toán không ghi thành dữ liệu đo và không xác nhận độ chính xác.</p>
            </div>
            <Flame size={24} />
          </header>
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
            <button className="btn btn-primary" disabled={busy || !selected}>
              <CalculatorIcon />
              Tính kịch bản
            </button>
          </form>
          {estimate && (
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
          )}
        </section>
      )}
      {tab === 'measurements' && (
        <>
          <section className="energy-panel">
            <header>
              <div>
                <h2>Ghi nhận tiêu thụ sau chuyến</h2>
                <p>
                  Động cơ chính và máy lạnh dùng bộ đếm riêng. Không dùng số tiền mua nhiên liệu
                  thay cho tiêu thụ.
                </p>
              </div>
              <Fuel size={24} />
            </header>
            <form onSubmit={submit}>
              <div className="energy-fields">
                {profilePicker}
                <label>
                  Chuyến đã hoàn tất
                  <select
                    aria-label="Chuyến đã hoàn tất"
                    value={observedTrip}
                    required
                    onChange={(e) => chooseTrip(e.target.value)}
                  >
                    <option value="">Chọn chuyến</option>
                    {fixedTripId && !trips.items.some((t) => t.id === fixedTripId) && (
                      <option value={fixedTripId}>{fixedTripId}</option>
                    )}
                    {trips.items.map((t) => (
                      <option value={t.id} key={t.id}>
                        {t.tripCode}
                      </option>
                    ))}
                  </select>
                </label>
              </div>
              <Pagination {...trips} label="chuyến hoàn tất" />
              <div className="energy-fields">
                <label>
                  Phương pháp
                  <select
                    value={measurement.method}
                    onChange={(e) =>
                      setMeasurement((m) => ({
                        ...m,
                        method: e.target.value,
                        refueled: '0',
                        removed: '0'
                      }))
                    }
                  >
                    <option value="CAN_CONSUMED_COUNTER">
                      Bộ đếm nhiên liệu đã tiêu thụ (CAN/OBD)
                    </option>
                    <option value="TANK_BALANCE">Cân bằng tồn bồn</option>
                  </select>
                </label>
                {[
                  ['from', 'Bắt đầu khoảng đo'],
                  ['to', 'Kết thúc khoảng đo']
                ].map(([key, label]) => (
                  <label key={key}>
                    {label}
                    <input
                      type="datetime-local"
                      step="1"
                      required
                      value={measurement[key]}
                      onChange={(e) => observationField(key, e.target.value)}
                    />
                  </label>
                ))}
                {[
                  ['start', 'Chỉ số/tồn đầu'],
                  ['end', 'Chỉ số/tồn cuối']
                ].map(([key, label]) => (
                  <label key={key}>
                    {label} (lít)
                    <input
                      type="number"
                      min="0"
                      step="any"
                      required
                      value={measurement[key]}
                      onChange={(e) => observationField(key, e.target.value)}
                    />
                  </label>
                ))}
                {measurement.method === 'TANK_BALANCE' &&
                  [
                    ['refueled', 'Nạp thêm'],
                    ['removed', 'Xuất/chuyển không đốt']
                  ].map(([key, label]) => (
                    <label key={key}>
                      {label} (lít)
                      <input
                        type="number"
                        min="0"
                        step="any"
                        required
                        value={measurement[key]}
                        onChange={(e) => observationField(key, e.target.value)}
                      />
                    </label>
                  ))}
                {[['actualPayloadKg', 'Khối lượng hàng thực đối chiếu (kg)']].map(
                  ([key, label]) => (
                    <label key={key}>
                      {label}
                      <input
                        type="number"
                        step="any"
                        min="0"
                        value={measurement[key]}
                        onChange={(e) => observationField(key, e.target.value)}
                      />
                    </label>
                  )
                )}
                <label>
                  Nguồn phiếu cân / tải trọng thực
                  <input
                    value={measurement.payloadEvidenceReference}
                    onChange={(e) => observationField('payloadEvidenceReference', e.target.value)}
                    placeholder="Cần để mẫu được dùng kiểm chứng mô hình"
                  />
                </label>
                {[
                  ['auxStart', 'Bộ đếm phụ trợ đầu'],
                  ['auxEnd', 'Bộ đếm phụ trợ cuối']
                ].map(([key, label]) => (
                  <label key={key}>
                    {label} (lít, nếu có)
                    <input
                      type="number"
                      min="0"
                      step="any"
                      value={measurement[key]}
                      onChange={(e) => observationField(key, e.target.value)}
                    />
                  </label>
                ))}
              </div>
              <SegmentEditor rows={segments} onChange={setSegments} />
              <label>
                Bằng chứng chỉ số và khoảng đo
                <textarea
                  value={measurement.reference}
                  minLength={10}
                  maxLength={2000}
                  required
                  onChange={(e) => observationField('reference', e.target.value)}
                  placeholder="Mã bản ghi CAN, biên bản chốt bồn, nguồn GPS, khoảng thời gian…"
                />
              </label>
              <button className="btn btn-primary" disabled={busy || !selected || !observedTrip}>
                Nộp phép đo để thẩm định
              </button>
            </form>
          </section>
          <section className="energy-panel">
            <h2>Danh sách phép đo</h2>
            {observationRemote.error && <p role="alert">{observationRemote.error}</p>}
            <div className="energy-table-scroll">
              <table>
                <thead>
                  <tr>
                    <th>Chuyến</th>
                    <th>Tiêu thụ động cơ</th>
                    <th>CO₂ TTW được duyệt</th>
                    <th>Trạng thái</th>
                    <th>Thẩm định</th>
                  </tr>
                </thead>
                <tbody>
                  {observations.items.map((row) => (
                    <tr key={row.id}>
                      <td>
                        {row.trip_code}
                        <small>
                          {row.method === 'CAN_CONSUMED_COUNTER' ? 'Bộ đếm CAN' : 'Cân bằng bồn'}
                        </small>
                      </td>
                      <td>{fmt(row.actual_main_liters, ' lít')}</td>
                      <td>{fmt(row.ttwMainCo2Kg, ' kg')}</td>
                      <td>
                        <span className="energy-status">{status[row.status] || row.status}</span>
                        {!row.profile_frozen_before_trip && (
                          <small>Không dùng kiểm chứng: hồ sơ tạo sau chuyến</small>
                        )}
                        {row.feature_quality !== 'READY_FOR_RETROSPECTIVE_VALIDATION' && (
                          <small>Thiếu dữ liệu tải/dốc/đề-pa hoặc chưa khớp GPS</small>
                        )}
                      </td>
                      <td>
                        {canAudit &&
                        row.status === 'SUBMITTED' &&
                        row.submitted_by !== user?.username ? (
                          <button
                            className="btn btn-secondary"
                            onClick={() => openReview(row.id)}
                            disabled={busy}
                          >
                            Xem bằng chứng
                          </button>
                        ) : (
                          row.reviewed_by || 'Chờ người thẩm định khác'
                        )}
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
            {!observations.items.length && (
              <p className="energy-empty">
                Chưa có phép đo phù hợp. Không suy đoán số liệu từ trạng thái hoàn tất chuyến.
              </p>
            )}
            <Pagination {...observations} label="phép đo nhiên liệu" />
          </section>
        </>
      )}
      {review && (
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
      )}
    </main>
  );
}
function CalculatorIcon() {
  return <Gauge size={16} />;
}
