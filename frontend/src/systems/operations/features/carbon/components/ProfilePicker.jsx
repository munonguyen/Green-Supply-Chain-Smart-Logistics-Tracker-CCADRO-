import React from 'react';
export default function ProfilePicker({ profiles, selected, onChange }) {
  return (
    <label>
      Hồ sơ xe
      <select
        aria-label="Hồ sơ xe"
        value={selected?.id || ''}
        onChange={(e) => {
          onChange(e.target.value);
        }}
      >
        <option value="">Chưa có hồ sơ</option>
        {profiles.map((p) => (
          <option value={p.id} key={p.id}>
            {p.vehicle_code} · {p.plate_number} · phiên bản {p.revision + 1}
          </option>
        ))}
      </select>
    </label>
  );
}
