import { useEffect, useState } from 'react';

const DRAWER_QUERY = '(max-width: 768px)';

export function isDrawerViewport() {
  return typeof window !== 'undefined' && Boolean(window.matchMedia?.(DRAWER_QUERY).matches);
}

export function useResponsiveSidebar() {
  const [collapsed, setCollapsed] = useState(isDrawerViewport);

  useEffect(() => {
    const media = window.matchMedia?.(DRAWER_QUERY);
    if (!media) return;
    const onChange = event => setCollapsed(event.matches);
    media.addEventListener('change', onChange);
    return () => media.removeEventListener('change', onChange);
  }, []);

  useEffect(() => {
    if (collapsed || !isDrawerViewport()) return;
    const closeOnEscape = event => {
      if (event.key === 'Escape') setCollapsed(true);
    };
    window.addEventListener('keydown', closeOnEscape);
    return () => window.removeEventListener('keydown', closeOnEscape);
  }, [collapsed]);

  return [collapsed, setCollapsed];
}
