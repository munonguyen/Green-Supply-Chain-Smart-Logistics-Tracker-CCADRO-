export const roles = {
  OPERATOR: "Điều phối",
  DRIVER: "Tài xế",
  CUSTOMER: "Khách hàng",
};
export const statuses = {
  NEW: "Mới tạo",
  ASSIGNED: "Đã phân công",
  IN_TRANSIT: "Đang vận chuyển",
  DELIVERED: "Đã giao hàng",
  COMPLETED: "Hoàn tất chu kỳ",
  CANCELLED: "Đã hủy",
};
export const fuelStatuses = {
  MISSING: "Chưa khai nhiên liệu",
  SUBMITTED: "Chờ duyệt nhiên liệu",
  APPROVED: "Đã duyệt",
  REJECTED: "Bị từ chối",
};
export const number = (value, unit = "") =>
  value == null
    ? "Chưa có dữ liệu"
    : `${Number(value).toLocaleString("vi-VN", { maximumFractionDigits: 3 })}${unit}`;
export const date = (value) =>
  value ? new Date(value).toLocaleString("vi-VN") : "—";
