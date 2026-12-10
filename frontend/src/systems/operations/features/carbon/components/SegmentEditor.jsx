import React from 'react';
import { Plus } from 'lucide-react';
import { newSegment } from '../energyModel';
export default function SegmentEditor({ rows, onChange }) {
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
                    step={key === 'stopStartCount' ? '1' : 'any'}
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
