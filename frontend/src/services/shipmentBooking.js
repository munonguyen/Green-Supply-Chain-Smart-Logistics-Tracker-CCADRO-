import { api } from './api';

// This is a pending request draft, never a shipment record or a successful DB write.
const storageKey = (username) => `verdant_pending_booking_${username}`;
export function pendingBooking(username) {
  const raw = sessionStorage.getItem(storageKey(username));
  if (!raw) return null;
  const draft = JSON.parse(raw);
  if (!draft.key || !draft.payload) throw new Error('Yêu cầu đang chờ không hợp lệ. Liên hệ điều hành trước khi đặt lại.');
  return draft;
}
export async function submitShipmentBooking(username, payload) {
  const draft = pendingBooking(username) || { key: crypto.randomUUID(), payload };
  // Persist before the POST so a reload/lost response retries the identical request.
  sessionStorage.setItem(storageKey(username), JSON.stringify(draft));
  try {
    const response = await api.createShipment(draft.payload, draft.key);
    if (!response?.result?.id) throw new Error('Chưa nhận được xác nhận lưu vận đơn');
    sessionStorage.removeItem(storageKey(username));
    return response.result;
  } catch (error) {
    // A definite validation rejection did not commit. Ambiguous failures keep the draft.
    if ([400, 422].includes(error.status)) sessionStorage.removeItem(storageKey(username));
    throw error;
  }
}
