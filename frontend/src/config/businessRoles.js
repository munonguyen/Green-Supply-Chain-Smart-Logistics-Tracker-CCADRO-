export const businessRoleLabels = Object.freeze({
  ADMIN: 'Quản trị hệ thống', OPERATOR: 'Điều hành', DRIVER: 'Tài xế và giao hàng', CUSTOMER: 'Khách hàng'
});

// Older servers and the offline demo expose only the operational profile code.
const profiles = {
  ADMIN: ['ADMIN'],
  OPERATOR: ['DISPATCHER', 'SAFETY_MANAGER', 'ESG_AUDITOR', 'HUB_MANAGER', 'HUB_AUDITOR', 'SHIPPER', 'OPERATOR'],
  DRIVER: ['DRIVER', 'HUB_SHIPPER'],
  CUSTOMER: ['CUSTOMER']
};
export function businessRole(profile) {
  return Object.keys(profiles).find(group => profiles[group].includes(profile));
}
export function scopedProfile(profile, hub, shipper) {
  if (!hub?.trim()) return profile;
  if (profile === 'DRIVER') return 'HUB_SHIPPER';
  if (profile === 'OPERATOR') return shipper?.trim() ? 'HUB_SHIPPER' : 'HUB_MANAGER';
  return profile;
}
export function profileChoices(catalogue, group) {
  const available = catalogue.filter(row => (row.businessRole || businessRole(row.name)) === group).map(row => row.name);
  // Prefer the existing specialist default to an unrestricted central operator when creating accounts.
  return [...new Set([...(profiles[group] || []).filter(name => available.includes(name)), ...available])];
}
