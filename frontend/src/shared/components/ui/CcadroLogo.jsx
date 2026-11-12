import React from 'react';

export default function BrandLogo({
  size = 40,
  showText = false,
  title = 'Verdant',
  subtitle = 'Điều hành vận tải',
  className = ''
}) {
  return (
    <span className={`lv-brand ${className}`.trim()}>
      <img src="/brand/verdant.svg" width={size} height={size} alt={showText ? '' : title} />
      {showText && (
        <span className="lv-brand-copy">
          <strong>{title}</strong>
          {subtitle && <small>{subtitle}</small>}
        </span>
      )}
    </span>
  );
}
