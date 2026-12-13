import React, { forwardRef } from 'react';

export function Button({
  variant = 'primary',
  busy = false,
  disabled,
  className = '',
  children,
  ...props
}) {
  return (
    <button
      {...props}
      className={`ds-button ds-button-${variant} ${className}`}
      disabled={disabled || busy}
      aria-busy={busy || props['aria-busy']}
    >
      {children}
    </button>
  );
}
export const Input = forwardRef(function Input(
  { invalid, errorId, className = '', ...props },
  ref
) {
  return (
    <input
      {...props}
      ref={ref}
      className={`ds-input ${className}`}
      aria-invalid={invalid ?? props['aria-invalid']}
      aria-describedby={errorId || props['aria-describedby']}
    />
  );
});
export const Select = forwardRef(function Select(
  { invalid, errorId, className = '', ...props },
  ref
) {
  return (
    <select
      {...props}
      ref={ref}
      className={`ds-input ${className}`}
      aria-invalid={invalid ?? props['aria-invalid']}
      aria-describedby={errorId || props['aria-describedby']}
    />
  );
});
export function Badge({ children, variant = 'info', className = '' }) {
  return <span className={`ds-badge ds-badge-${variant} ${className}`}>{children}</span>;
}
export function DataTable({ children, caption, className = '', ...props }) {
  return (
    <div className="ds-table-scroll">
      <table {...props} className={`ds-table ${className}`}>
        {caption && <caption>{caption}</caption>}
        {children}
      </table>
    </div>
  );
}
