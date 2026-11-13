import { BRAND_ICON, BRAND_NAME } from '@/config/brand';
import React from 'react';

export default function BrandLogo({
  size = 40,
  showText = false,
  title = BRAND_NAME,
  subtitle = 'Điều hành vận tải',
  className = ''
}) {
  return (
    <span className={`lv-brand ${className}`.trim()}>
      <img src={BRAND_ICON} width={size} height={size} alt={showText ? '' : title} />
      {showText && (
        <span className="lv-brand-copy">
          <strong>{title}</strong>
          {subtitle && <small>{subtitle}</small>}
        </span>
      )}
    </span>
  );
}
