import React, { useState } from 'react';
import './account-role-picker.css';
import { businessRoleLabels, isCoreRole } from '../../../../config/businessRoles';

export default function AccountRolePicker({ value, catalogue, onChange, confirm = false, disabled = false }) {
  const [draft, setDraft] = useState(value);
  const selected = confirm ? draft : value;
  const available = Object.keys(businessRoleLabels).filter(role => catalogue.some(row => row.name === role));
  function select(role) {
    if (confirm) setDraft(role);
    else onChange(role);
  }
  return <div className="account-role-picker">
    <label>Vai trò nghiệp vụ
      <select className="form-control" disabled={disabled} value={selected || ''} onChange={e => select(e.target.value)}>
        {!isCoreRole(selected) && <option value={selected || ''} disabled>{selected ? `Vai trò cũ: ${selected}` : 'Chọn vai trò'}</option>}
        {available.map(role => <option key={role} value={role}>{businessRoleLabels[role]}</option>)}
      </select>
    </label>
    {!isCoreRole(value) && value && <small>Quyền hiện tại giữ nguyên. Chọn vai trò mới rồi lưu để chuyển đổi.</small>}
    {confirm && selected !== value && isCoreRole(selected) && <button className="btn btn-secondary" type="button" disabled={disabled}
      onClick={() => onChange(selected)}>Lưu phân quyền</button>}
  </div>;
}
