import React from 'react';
import { Badge } from './Controls';
export { default as ModalDialog } from './ModalDialog';
export { Button, Input, Select, Badge, DataTable } from './Controls';
import CcadroLogo from './CcadroLogo';
import CountingNumber from '../../effects/CountingNumber';
import ElasticSearchBar from '../search/ElasticSearchBar';
import SearchField from '../search/SearchField';
import SearchToolbar from '../search/SearchToolbar';
import GrabDriverAvatar from '../account/GrabDriverAvatar';
import Reveal from '../../effects/Reveal';
import ShimmeringText from '../../effects/ShimmeringText';
import SidebarAccountCard from '../account/SidebarAccountCard';
import UserAccountMenu from '../account/UserAccountMenu';
import AccountSettingsModal from '../account/AccountSettingsModal';

/**
 * Representative shared UI module:
 * - Exports reusable layout/form/KPI/modal/banner primitives for all domain systems.
 * - Re-exports common shared UI components so features have one canonical import entry.
 */

export const sharedInputStyle = {
  padding: 'var(--control-padding)',
  borderRadius: 'var(--control-radius)',
  border: '1px solid var(--border-color, #cbd5e1)',
  background: 'var(--bg-card, #ffffff)',
  color: 'var(--text-main, #0f172a)',
  fontSize: 'var(--text-control)',
  width: '100%',
  boxSizing: 'border-box'
};

export const sharedLabelStyle = {
  display: 'grid',
  gap: 5,
  fontSize: '0.81rem',
  fontWeight: 600
};

export const sharedModalBackdropStyle = {
  position: 'fixed',
  inset: 0,
  background: 'rgba(2, 6, 23, 0.72)',
  display: 'flex',
  alignItems: 'center',
  justifyContent: 'center',
  padding: 16,
  zIndex: 1200
};

export function StatusBanner({ status, onDismiss, children }) {
  if (!status?.message) return null;
  const ok = Boolean(status.ok);
  return (
    <div
      role="status"
      style={{
        padding: '12px 16px',
        borderRadius: 10,
        background: ok ? 'var(--accent-green-dim)' : 'var(--accent-red-dim)',
        border: `1px solid ${ok ? 'var(--accent-green)' : 'var(--accent-red)'}`,
        color: ok ? 'var(--accent-green)' : 'var(--accent-red)',
        fontSize: '0.84rem',
        fontWeight: 600,
        display: 'flex',
        justifyContent: 'space-between',
        alignItems: 'flex-start',
        gap: 10
      }}
    >
      <div>
        <div>{status.message}</div>
        {children}
      </div>
      {onDismiss && (
        <button
          type="button"
          onClick={onDismiss}
          aria-label="Đóng thông báo"
          style={{
            background: 'transparent',
            border: 'none',
            color: 'inherit',
            cursor: 'pointer',
            fontWeight: 800,
            lineHeight: 1
          }}
        >
          ✕
        </button>
      )}
    </div>
  );
}

export function KpiStatCard({ label, value, color, subtitle }) {
  return (
    <div className="card" style={{ padding: '14px 16px' }}>
      <div style={{ fontSize: '0.76rem', color: 'var(--text-muted)', fontWeight: 600 }}>
        {label}
      </div>
      <div style={{ fontSize: '1.5rem', fontWeight: 800, marginTop: 4, color }}>{value}</div>
      {subtitle && (
        <div style={{ fontSize: '0.74rem', color: 'var(--text-muted)', marginTop: 2 }}>
          {subtitle}
        </div>
      )}
    </div>
  );
}

export function StatusBadge({ badgeClass = 'badge-blue', label }) {
  return <Badge className={`badge ${badgeClass}`}>{label}</Badge>;
}

export function FormField({ label, style, children }) {
  return (
    <label style={{ ...sharedLabelStyle, ...style }}>
      {label}
      {children}
    </label>
  );
}

export {
  CcadroLogo,
  CountingNumber,
  ElasticSearchBar,
  SearchField,
  SearchToolbar,
  GrabDriverAvatar,
  Reveal,
  ShimmeringText,
  SidebarAccountCard,
  UserAccountMenu,
  AccountSettingsModal
};
