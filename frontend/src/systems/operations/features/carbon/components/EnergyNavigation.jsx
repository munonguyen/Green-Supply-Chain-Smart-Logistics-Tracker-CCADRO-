import React, { useRef } from 'react';
import { BadgeCheck, FlaskConical, Truck, ClipboardList } from 'lucide-react';
const tabs = [
  ['overview', 'Bằng chứng & sai số', BadgeCheck],
  ['scenario', 'Kịch bản tiêu thụ', FlaskConical],
  ['profiles', 'Hồ sơ xe', Truck],
  ['measurements', 'Phép đo theo chuyến', ClipboardList]
];
export default function EnergyNavigation({ value, onChange, id }) {
  const buttons = useRef([]);
  const move = (event, index) => {
    const directions = { ArrowRight: 1, ArrowLeft: -1 };
    const next =
      event.key === 'Home'
        ? 0
        : event.key === 'End'
          ? tabs.length - 1
          : directions[event.key]
            ? (index + directions[event.key] + tabs.length) % tabs.length
            : null;
    if (next == null) return;
    event.preventDefault();
    onChange(tabs[next][0]);
    buttons.current[next]?.focus();
  };
  return (
    <div className="energy-tabs" role="tablist" aria-label="Năng lượng và kiểm chứng">
      {tabs.map(([key, label, Icon], index) => (
        <button
          key={key}
          ref={(element) => {
            buttons.current[index] = element;
          }}
          id={`${id}-${key}`}
          aria-controls={`${id}-panel`}
          type="button"
          role="tab"
          aria-selected={value === key}
          tabIndex={value === key ? 0 : -1}
          className={value === key ? 'is-active' : ''}
          onClick={() => onChange(key)}
          onKeyDown={(event) => move(event, index)}
        >
          <Icon size={17} />
          {label}
        </button>
      ))}
    </div>
  );
}
