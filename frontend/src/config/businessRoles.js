export const businessRoleLabels = Object.freeze({
  ADMIN: 'Quản trị hệ thống',
  OPERATOR: 'Điều hành',
  REVIEWER: 'Kiểm duyệt & chất lượng',
  DRIVER: 'Tài xế và giao hàng',
  CUSTOMER: 'Khách hàng'
});

// Older servers and the offline demo expose only the operational profile code.
const profiles = {
  ADMIN: ['ADMIN'],
  OPERATOR: [
    'DISPATCHER',
    'SAFETY_MANAGER',
    'ESG_AUDITOR',
    'HUB_MANAGER',
    'HUB_AUDITOR',
    'SHIPPER',
    'OPERATOR'
  ],
  REVIEWER: ['REVIEWER'],
  DRIVER: ['DRIVER', 'HUB_SHIPPER'],
  CUSTOMER: ['CUSTOMER']
};
export function businessRole(profile) {
  return Object.keys(profiles).find((group) => profiles[group].includes(profile));
}
export function scopedProfile(profile, hub, shipper) {
  if (!hub?.trim()) return profile;
  if (profile === 'DRIVER') return 'HUB_SHIPPER';
  if (profile === 'OPERATOR') return shipper?.trim() ? 'HUB_SHIPPER' : 'HUB_MANAGER';
  return profile;
}
// Account administration assigns the actual role code, not a specialist hidden behind a group.
export function isCoreRole(role) {
  return Object.hasOwn(businessRoleLabels, role);
}
export function profileChoices(catalogue, group) {
  return isCoreRole(group) && catalogue.some((row) => row.name === group) ? [group] : [];
}
