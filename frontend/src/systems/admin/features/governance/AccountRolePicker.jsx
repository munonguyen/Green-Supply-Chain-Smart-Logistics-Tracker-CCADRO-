import React, { useState } from 'react';
import './account-role-picker.css';
import { businessRole, businessRoleLabels, profileChoices } from '../../../../config/businessRoles';
import { ENTERPRISE_ROLES } from '../../../../context/AuthContext';

export default function AccountRolePicker({ value, catalogue, onChange, confirm = false, disabled = false }) {
  const [draft, setDraft] = useState(value);
  const selected = confirm ? draft : value;
  const group = catalogue.find(row => row.name === selected)?.businessRole || businessRole(selected);
  const choices = profileChoices(catalogue, group);
  function select(profile) {
    if (confirm) setDraft(profile);
    else onChange(profile);
  }
  return <div className="account-role-picker">
    <label>Vai trò nghiệp vụ
      <select className="form-control" disabled={disabled} value={group || ''} onChange={e => select(profileChoices(catalogue, e.target.value)[0])}>
        {!group && <option value="">Chọn vai trò</option>}
        {Object.entries(businessRoleLabels).filter(([key]) => profileChoices(catalogue, key).length > 0)
          .map(([key, label]) => <option key={key} value={key}>{label}</option>)}
      </select>
    </label>
    {choices.length > 1 && <label>Phạm vi công việc
      <select className="form-control" disabled={disabled} value={selected} onChange={e => select(e.target.value)}>
        {choices.map(name => <option key={name} value={name}>{ENTERPRISE_ROLES[name]?.fullName || name}</option>)}
      </select>
    </label>}
    {choices.length === 1 && selected !== group && <small>{ENTERPRISE_ROLES[selected]?.fullName || selected}</small>}
    {confirm && selected !== value && <button className="btn btn-secondary" type="button" disabled={disabled}
      onClick={() => onChange(selected)}>Lưu phân quyền</button>}
  </div>;
}
