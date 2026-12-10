/**
 * Danh mục chi tiết mã SKU sản phẩm và tiêu chuẩn kỹ thuật đóng gói hàng hóa
 * phục vụ quản lý, kiểm đếm và điều phối container/chặng cuối.
 */

export const CARGO_CATEGORY_META = {
  FMCG_DRY: {
    label: 'Hàng tiêu dùng nhanh (FMCG Khô)',
    shortLabel: 'FMCG_DRY',
    tone: 'emerald',
    description: 'Hàng tiêu dùng đóng gói bao bì khô, nhiệt độ thường'
  },
  COLD_CHILLED: {
    label: 'Chuỗi cung ứng lạnh bảo ôn (2°C - 8°C)',
    shortLabel: 'COLD_CHILLED',
    tone: 'cyan',
    description: 'Thực phẩm tươi, sữa và chế phẩm giữ mát'
  },
  COLD_FROZEN: {
    label: 'Chuỗi cung ứng cấp đông sâu (-18°C)',
    shortLabel: 'COLD_FROZEN',
    tone: 'blue',
    description: 'Thủy hải sản, thịt tươi cấp đông IQF'
  },
  HIGH_VALUE_TECH: {
    label: 'Công nghệ cao & Vi mạch bán dẫn',
    shortLabel: 'HIGH_VALUE_TECH',
    tone: 'indigo',
    description: 'Linh kiện bán dẫn, vi mạch điện tử giá trị cao'
  },
  CHEMICAL: {
    label: 'Hóa chất & Vật tư kỹ thuật chuyên dụng',
    shortLabel: 'CHEMICAL',
    tone: 'amber',
    description: 'Vật liệu nhựa nguyên sinh, hóa chất tinh khiết'
  }
};

export const CARGO_STATUS_META = {
  IN_CONTAINER: { label: 'Trong container', tone: 'purple' },
  AT_HUB: { label: 'Đã đến bưu cục', tone: 'blue' },
  PENDING: { label: 'Chờ phân bổ', tone: 'amber' },
  ASSIGNED: { label: 'Đã phân công', tone: 'sky' },
  ASSIGNED_TO_SHIPPER: { label: 'Đã phân công shipper', tone: 'sky' },
  OUT_FOR_DELIVERY: { label: 'Đang giao chặng cuối', tone: 'amber' },
  DELIVERED_POD: { label: 'Đã giao (Ký ePOD)', tone: 'emerald' },
  DELIVERED: { label: 'Đã giao thành công', tone: 'emerald' },
  DELIVERY_FAILED: { label: 'Giao thất bại', tone: 'rose' },
  FAILED: { label: 'Lỗi giao nhận', tone: 'rose' }
};

/** Return only source-provided product lines. Aggregate parcels/weight do not establish SKU or lot identity. */
export function getManifestProducts(item) {
  if (!item) return [];
  const rows = Array.isArray(item.products)
    ? item.products
    : Array.isArray(item.skuList)
      ? item.skuList
      : [];
  return rows.filter((row) => row && typeof row === 'object').map((row) => ({ ...row }));
}
