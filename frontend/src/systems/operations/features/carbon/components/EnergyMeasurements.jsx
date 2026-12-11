import React from 'react';
import { Fuel } from 'lucide-react';
import Pagination from '../../../../../shared/components/pagination/Pagination';
import SegmentEditor from './SegmentEditor';
import { fmt, status, isSameActor } from '../energyModel';

export default function EnergyMeasurements({
  profilePicker,
  submit,
  observedTrip,
  chooseTrip,
  fixedTripId,
  trips,
  measurement,
  setMeasurement,
  observationField,
  segments,
  setSegments,
  busy,
  selected,
  observationRemote,
  observations,
  canAudit,
  canSubmit,
  user,
  openReview
}) {
  return (
    <>
      <section className="energy-panel">
        <h2>Danh sách phép đo</h2>
        <p>
          CO₂ TTW ở bảng này là tham khảo theo bộ hệ số Energy. Quyết toán dùng hệ số phù hợp nhiên
          liệu và phạm vi đã được duyệt trong sổ carbon của chuyến.
        </p>
        {observationRemote.error && <p role="alert">{observationRemote.error}</p>}
        <div className="energy-table-scroll">
          <table>
            <thead>
              <tr>
                <th>Chuyến</th>
                <th>Tiêu thụ động cơ</th>
                <th>CO₂ TTW tham khảo</th>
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
                    <span className="energy-status" data-status={row.status}>
                      {status[row.status] || row.status}
                    </span>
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
                    !isSameActor(row.submitted_by, user?.username) ? (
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
      {canSubmit && (
        <section className="energy-panel">
          <header>
            <div>
              <h2>Ghi nhận tiêu thụ sau chuyến</h2>
              <p>
                Động cơ chính và máy lạnh dùng bộ đếm riêng. Không dùng số tiền mua nhiên liệu thay
                cho tiêu thụ.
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
              {[['actualPayloadKg', 'Khối lượng hàng thực đối chiếu (kg)']].map(([key, label]) => (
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
              ))}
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
      )}
    </>
  );
}
