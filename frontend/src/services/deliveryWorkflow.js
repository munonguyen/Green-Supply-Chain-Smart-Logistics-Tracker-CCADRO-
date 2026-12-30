// Each stage is acknowledged by its owning service. Retrying uses the same trip/POD identity.
export async function completeContainerDelivery(api, input) {
  const { tripId, shipmentId, containerCode, recipientName, signature, notes } = input;
  if (!tripId || !shipmentId || !containerCode || !recipientName?.trim() || !signature?.startsWith('data:image/')) {
    throw new Error('Cần chuyến, vận đơn, người nhận và chữ ký trực tiếp để xác nhận bàn giao.');
  }
  let podCommitted = false;
  try {
    const response = await api.submitCarbonPod({ tripId, shipmentId, recipientName: recipientName.trim(), signatureUrl: signature });
    const pod = response?.result;
    if (response?.code !== 1000 || pod?.tripId !== tripId) throw new Error('Chưa có xác nhận lưu biên bản giao hàng.');
    podCommitted = true;
    const confirmation = await api.submitContainerEpod(containerCode, { recipientName: recipientName.trim(), signature, notes: notes?.trim() || '' });
    const container = confirmation?.result;
    if (confirmation?.code !== 1000 || container?.containerCode !== containerCode || container?.status !== 'DELIVERED') {
      throw new Error('Chưa có xác nhận bàn giao container từ hệ thống.');
    }
    return { container, pod };
  } catch (cause) {
    const error = new Error(cause?.message || 'Chưa hoàn tất xác nhận bàn giao.', { cause });
    error.podCommitted = podCommitted;
    error.traceId = cause?.traceId;
    throw error;
  }
}
