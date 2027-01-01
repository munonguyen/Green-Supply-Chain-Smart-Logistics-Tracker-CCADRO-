import React from 'react';
import { Truck } from 'lucide-react';
import Pagination from '../../../../../shared/components/pagination/Pagination';
import { fields } from '../energyModel';

const sections = [
  {
    title: 'Tải trọng & kích thước',
    note: 'Thông số của tổ hợp xe và container, theo hồ sơ kỹ thuật.',
    keys: ['emptyMassKg', 'maxGrossMassKg', 'heightMeters', 'widthMeters', 'lengthMeters']
  },
  {
    title: 'Động lực học & nhiên liệu',
    note: 'Thông số OEM hoặc thử nghiệm; không dùng định mức giả định.',
    keys: [
      'dragAreaM2',
      'rollingResistance',
      'engineEfficiency',
      'drivetrainEfficiency',
      'fuelEnergyMjPerLiter'
    ]
  },
  {
    title: 'Tiêu hao theo trạng thái vận hành',
    note: 'Tách chạy không tải, chờ nổ máy và thiết bị phụ trợ.',
    keys: [
      'movingNoLoadLitersPerHour',
      'idleLitersPerHour',
      'coldStartExtraLiters',
      'auxiliaryLitersPerHour'
    ]
  }
];
export default function EnergyProfiles({
  profileList,
  profilePicker,
  canAudit,
  saveProfile,
  vehicleId,
  chooseVehicle,
  vehicles,
  parameters,
  setParameters,
  evidence,
  setEvidence,
  busy
}) {
  return (
    <section className="energy-panel">
      <header>
        <div>
          <h2>Hồ sơ kỹ thuật theo xe</h2>
          <p>
            Nhập từ OEM, thử nghiệm hoặc nguồn đối chiếu. Mỗi lần sửa tạo một phiên bản riêng và cần
            kiểm chứng lại.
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
          {sections.map((section) => (
            <fieldset className="energy-form-section" key={section.title}>
              <legend>{section.title}</legend>
              <p>{section.note}</p>
              <div className="energy-fields">
                {fields
                  .filter(([key]) => section.keys.includes(key))
                  .map(([key, label, unit]) => (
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
            </fieldset>
          ))}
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
          <button type="submit" className="btn btn-primary" disabled={busy || !vehicleId}>
            Lưu phiên bản hồ sơ
          </button>
        </form>
      ) : (
        <p className="energy-empty">
          Quản trị viên hoặc kiểm toán phát thải quản lý phiên bản hồ sơ.
        </p>
      )}
    </section>
  );
}
