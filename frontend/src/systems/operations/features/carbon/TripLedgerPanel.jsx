import React, { useCallback, useEffect, useState } from 'react';
import { api } from '../../../../services/api';
import { useAuth } from '../../../../context/AuthContext';

const amount = (n, gas) =>
  n == null ? 'Chưa đủ dữ liệu' : `${Number(n).toLocaleString('vi-VN')} kg ${gas}`;
const labels = {
  BLOCKED: 'Chưa có sổ đã công bố',
  CALCULATED: 'Đủ thành phần WTW',
  WTW_INCOMPLETE: 'WTW chưa đầy đủ',
  STALE_EVIDENCE: 'Chứng từ đã thay đổi; cần quyết toán lại'
};
const definition = (row) =>
  typeof row.definition_json === 'string' ? JSON.parse(row.definition_json) : row.definition_json;
export default function TripLedgerPanel({ tripId, onChange }) {
  const { user } = useAuth();
  const roles = [
    user?.role,
    ...(user?.roles || []).map((r) => (typeof r === 'string' ? r : r.name))
  ];
  const canSubmit = roles.some((r) => ['ADMIN', 'OPERATOR', 'DISPATCHER'].includes(r));
  const canAudit = roles.some((r) => ['ADMIN', 'ESG_AUDITOR'].includes(r));
  const [ledger, setLedger] = useState(null);
  const [evidence, setEvidence] = useState([]);
  const [error, setError] = useState('');
  const [notice, setNotice] = useState('');
  const [busy, setBusy] = useState(false);
  const newLeg = () => ({
    kind: 'LOADED',
    from: '',
    to: '',
    distanceKm: '',
    payloadTons: '',
    evidenceReference: ''
  });
  const [legs, setLegs] = useState([newLeg()]);
  const [operationReference, setOperationReference] = useState('');
  const [reviewReference, setReviewReference] = useState('');
  const [form, setForm] = useState({
    operationsId: '',
    fuelObservationId: '',
    electricityObservationId: '',
    mainFactorId: '',
    auxiliaryFactorId: '',
    auxiliaryCoverage: '',
    auxiliaryFuelType: '',
    auxiliaryFuelBlend: '',
    scopeEvidenceReference: '',
    country: '',
    fuelBlend: ''
  });
  const load = useCallback(
    async (signal) => {
      const [current, records] = await Promise.all([
        api.getTripLedger(tripId, { signal }),
        api.getLedgerEvidence(tripId, { signal })
      ]);
      if (!signal?.aborted) {
        setLedger(current.result);
        setEvidence(records.result || []);
      }
    },
    [tripId]
  );
  useEffect(() => {
    const abort = new AbortController();
    load(abort.signal).catch((e) => {
      if (!abort.signal.aborted) setError(e.message);
    });
    return () => abort.abort();
  }, [load]);
  const execute = async (action, message) => {
    setBusy(true);
    setError('');
    setNotice('');
    try {
      await action();
      await load();
      setNotice(message);
      onChange?.();
    } catch (e) {
      setError(e.message);
    } finally {
      setBusy(false);
    }
  };
  const approved = (kind) => evidence.filter((r) => r.kind === kind && r.status === 'APPROVED');
  const field = (name) => ({
    value: form[name],
    onChange: (e) => setForm((v) => ({ ...v, [name]: e.target.value }))
  });
  const selector = (name, kind, label, required = true) => (
    <label>
      {label}
      <select {...field(name)} required={required}>
        <option value="">Chọn chứng từ đã duyệt</option>
        {approved(kind).map((r) => (
          <option key={r.id} value={r.id}>
            {kind === 'FACTOR'
              ? `${definition(r).code} / ${definition(r).version}`
              : `${r.id} · ${r.reviewed_by}`}
          </option>
        ))}
      </select>
    </label>
  );
  const publish = (event) => {
    event.preventDefault();
    const payload = {
      ...form,
      fuelObservationId: form.fuelObservationId || null,
      electricityObservationId: form.electricityObservationId || null,
      auxiliaryFactorId:
        form.auxiliaryCoverage === 'SEPARATELY_METERED' ? form.auxiliaryFactorId : null,
      auxiliaryFuelType:
        form.auxiliaryCoverage === 'SEPARATELY_METERED' ? form.auxiliaryFuelType : null,
      auxiliaryFuelBlend:
        form.auxiliaryCoverage === 'SEPARATELY_METERED' ? form.auxiliaryFuelBlend : null,
      expectedVersion: ledger?.version || 0
    };
    execute(() => api.publishTripLedger(tripId, payload), 'Đã công bố phiên bản sổ carbon.');
  };
  const submitOperations = (event) => {
    event.preventDefault();
    execute(() => {
      const rows = legs.map((leg) => ({
        ...leg,
        from: new Date(leg.from).toISOString(),
        to: new Date(leg.to).toISOString(),
        distanceKm: Number(leg.distanceKm),
        payloadTons: Number(leg.payloadTons)
      }));
      return api.submitTripOperations(tripId, {
        from: rows[0].from,
        to: rows[rows.length - 1].to,
        legs: rows,
        allocationPolicy: 'SINGLE_SHIPMENT_WHOLE_INTERVAL_V1',
        evidenceReference: operationReference
      });
    }, 'Đã nộp chặng vận hành; cần người khác duyệt trước khi quyết toán.');
  };
  const updateLeg = (index, name, value) =>
    setLegs((rows) => rows.map((leg, i) => (i === index ? { ...leg, [name]: value } : leg)));
  const values = ledger?.eligibleAmounts;
  return (
    <section className="page-body energy-page" aria-label="Sổ carbon đã đối soát">
      <div className="energy-panel">
        <h2>Quyết toán từ năng lượng đã đối soát</h2>
        <p>
          ePOD xác nhận giao hàng. Kết thúc toàn bộ chuyến, kể cả chặng rỗng thuộc chu kỳ, rồi đối
          soát năng lượng trước khi công bố sổ.
        </p>
        {error && <p role="alert">{error}</p>}
        {notice && <p role="status">{notice}</p>}
        <p>
          <strong>{labels[ledger?.status] || ledger?.status || 'Đang tải'}</strong>
          {ledger?.version ? ` · Phiên bản ${ledger.version}` : ''}
        </p>
        <dl className="energy-metrics">
          <div>
            <dt>TTW CO₂</dt>
            <dd>{amount(values?.ttwCo2Kg, 'CO₂')}</dd>
          </div>
          <div>
            <dt>TTW CO₂e</dt>
            <dd>{amount(values?.ttwCo2eKg, 'CO₂e')}</dd>
          </div>
          <div>
            <dt>WTT CO₂e</dt>
            <dd>{amount(values?.wttCo2eKg, 'CO₂e')}</dd>
          </div>
          <div>
            <dt>WTW CO₂e</dt>
            <dd>{amount(values?.wtwCo2eKg, 'CO₂e')}</dd>
          </div>
        </dl>
        {ledger?.output && (
          <p>
            Chạy rỗng: {ledger.output.emptyRunningDistanceKm} km. Phân bổ toàn bộ khoảng đo cho đơn
            hàng chính theo chính sách một đơn/chuyến; không cộng phát thải chạy rỗng lần nữa.
          </p>
        )}
        <button
          type="button"
          className="btn btn-secondary"
          disabled={busy}
          onClick={() => execute(() => Promise.resolve(), 'Đã cập nhật sổ.')}
        >
          Cập nhật sổ
        </button>
        {ledger?.inputSnapshot && (
          <details>
            <summary>Nguồn đo, hệ số và dấu vết phiên bản</summary>
            <p>
              Chứng từ giữ số liệu lịch sử khi nguồn thay đổi. Chỉ các chỉ tiêu hiện hành ở trên
              được dùng để báo cáo.
            </p>
            <pre style={{ overflowX: 'auto', maxHeight: 400 }}>
              {JSON.stringify(ledger, null, 2)}
            </pre>
          </details>
        )}
        {canSubmit && (
          <details>
            <summary>Nộp chặng có tải, chạy rỗng và chờ</summary>
            <form onSubmit={submitOperations} className="energy-form">
              <p>
                Nhập theo thứ tự thời gian, phủ toàn bộ khoảng đo năng lượng. Thời gian theo múi giờ
                trên máy. Mỗi chặng cần chứng cứ tải và hành trình.
              </p>
              {legs.map((leg, index) => (
                <fieldset key={index}>
                  <legend>Chặng {index + 1}</legend>
                  <label>
                    Hoạt động
                    <select
                      value={leg.kind}
                      onChange={(e) => updateLeg(index, 'kind', e.target.value)}
                    >
                      <option value="LOADED">Có tải</option>
                      <option value="EMPTY">Chạy rỗng</option>
                      <option value="IDLE">Chờ tại chỗ</option>
                      <option value="PTO">PTO tại chỗ</option>
                    </select>
                  </label>
                  <label>
                    Bắt đầu
                    <input
                      type="datetime-local"
                      step="1"
                      value={leg.from}
                      onChange={(e) => updateLeg(index, 'from', e.target.value)}
                      required
                    />
                  </label>
                  <label>
                    Kết thúc
                    <input
                      type="datetime-local"
                      step="1"
                      value={leg.to}
                      onChange={(e) => updateLeg(index, 'to', e.target.value)}
                      required
                    />
                  </label>
                  <label>
                    Quãng đường (km)
                    <input
                      type="number"
                      min="0"
                      step="any"
                      value={leg.distanceKm}
                      onChange={(e) => updateLeg(index, 'distanceKm', e.target.value)}
                      required
                    />
                  </label>
                  <label>
                    Tải thực tế (tấn)
                    <input
                      type="number"
                      min="0"
                      step="any"
                      value={leg.payloadTons}
                      onChange={(e) => updateLeg(index, 'payloadTons', e.target.value)}
                      required
                    />
                  </label>
                  <label>
                    Chứng từ chặng
                    <input
                      value={leg.evidenceReference}
                      minLength={10}
                      onChange={(e) => updateLeg(index, 'evidenceReference', e.target.value)}
                      required
                    />
                  </label>
                  {legs.length > 1 && (
                    <button
                      type="button"
                      onClick={() => setLegs((rows) => rows.filter((_, i) => i !== index))}
                    >
                      Xóa chặng {index + 1}
                    </button>
                  )}
                </fieldset>
              ))}
              <button type="button" onClick={() => setLegs((rows) => [...rows, newLeg()])}>
                Thêm chặng
              </button>
              <label>
                Căn cứ toàn bộ chu kỳ
                <input
                  value={operationReference}
                  onChange={(e) => setOperationReference(e.target.value)}
                  minLength={10}
                  required
                />
              </label>
              <label>
                <input type="checkbox" required /> Toàn bộ chu kỳ thuộc đơn hàng chính của chuyến;
                phân bổ 100%, kể cả chạy rỗng và chờ.
              </label>
              <button disabled={busy} className="btn btn-primary">
                Nộp chứng từ chặng
              </button>
            </form>
          </details>
        )}
        {canAudit && (
          <>
            <h3>Thẩm định chứng từ đang chờ</h3>
            <label>
              Căn cứ đối chiếu độc lập
              <input
                value={reviewReference}
                onChange={(e) => setReviewReference(e.target.value)}
                minLength={10}
              />
            </label>
            <ul>
              {evidence
                .filter((r) => r.status === 'SUBMITTED')
                .map((r) => (
                  <li key={r.id}>
                    <details>
                      <summary>
                        {r.kind} · {r.submitted_by} · {r.id}
                      </summary>
                      <pre style={{ overflowX: 'auto' }}>
                        {JSON.stringify(definition(r), null, 2)}
                      </pre>
                    </details>
                    <button
                      disabled={busy || reviewReference.length < 10}
                      onClick={() =>
                        execute(
                          () =>
                            api.reviewLedgerEvidence(r.id, {
                              approve: true,
                              evidenceReference: reviewReference
                            }),
                          'Đã duyệt độc lập chứng từ.'
                        )
                      }
                    >
                      Duyệt
                    </button>
                    <button
                      disabled={busy || reviewReference.length < 10}
                      onClick={() =>
                        execute(
                          () =>
                            api.reviewLedgerEvidence(r.id, {
                              approve: false,
                              evidenceReference: reviewReference
                            }),
                          'Đã từ chối chứng từ.'
                        )
                      }
                    >
                      Từ chối
                    </button>
                  </li>
                ))}
            </ul>
            <details>
              <summary>Công bố quyết toán</summary>
              <form onSubmit={publish} className="energy-form">
                {selector('operationsId', 'OPERATIONS', 'Chặng và phạm vi vận hành')}
                <label>
                  Mã phép đo nhiên liệu đã duyệt
                  <input {...field('fuelObservationId')} placeholder="Để trống nếu dùng điện" />
                </label>
                {selector(
                  'electricityObservationId',
                  'ELECTRICITY',
                  'Phép đo điện (chỉ xe điện)',
                  false
                )}
                {selector('mainFactorId', 'FACTOR', 'Hệ số nguồn năng lượng chính')}
                <label>
                  Phạm vi thiết bị phụ trợ
                  <select {...field('auxiliaryCoverage')} required>
                    <option value="">Cần xác minh</option>
                    <option value="NONE_DECLARED">Không sử dụng phụ trợ trong khoảng đo</option>
                    <option value="INCLUDED_IN_MAIN">Đã nằm trong phép đo chính</option>
                    <option value="SEPARATELY_METERED">
                      Đo riêng, chưa nằm trong phép đo chính
                    </option>
                  </select>
                </label>
                {form.auxiliaryCoverage === 'SEPARATELY_METERED' && (
                  <>
                    {selector('auxiliaryFactorId', 'FACTOR', 'Hệ số phụ trợ')}
                    <label>
                      Loại pha trộn nhiên liệu phụ trợ
                      <input {...field('auxiliaryFuelBlend')} required />
                    </label>
                    <label>
                      Nhiên liệu phụ trợ
                      <select {...field('auxiliaryFuelType')} required>
                        <option value="">Chọn</option>
                        <option>DIESEL</option>
                        <option>GASOLINE</option>
                      </select>
                    </label>
                  </>
                )}
                <label>
                  Quốc gia sử dụng năng lượng (2 chữ in hoa)
                  <input {...field('country')} pattern="[A-Z]{2}" required />
                </label>
                <label>
                  Loại pha trộn đúng với hệ số
                  <input {...field('fuelBlend')} required />
                </label>
                <label>
                  Căn cứ phạm vi đo và phụ trợ
                  <input {...field('scopeEvidenceReference')} minLength={10} required />
                </label>
                <button className="btn btn-primary" disabled={busy}>
                  Công bố phiên bản mới
                </button>
              </form>
            </details>
          </>
        )}
      </div>
    </section>
  );
}
