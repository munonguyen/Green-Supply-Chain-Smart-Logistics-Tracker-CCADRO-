// Never manufacture a local success for an authenticated command.
export async function runHubCommand(command, refresh, notify, successMessage) {
  let response;
  try {
    response = await command();
    if ((response?.result ?? response?.data) == null) throw new Error('Máy chủ chưa xác nhận kết quả.');
  } catch (error) {
    notify(error?.message || 'Không thực hiện được yêu cầu.');
    return null;
  }
  try {
    const refreshed = await refresh();
    if (refreshed === false) throw new Error('Không tải lại được dữ liệu.');
  } catch {
    notify('Máy chủ đã ghi nhận; chưa tải lại được dữ liệu. Hãy tải lại trước thao tác tiếp theo.');
    return response.result ?? response.data;
  }
  notify(successMessage);
  return response.result ?? response.data;
}

export function readCurrentPosition() {
  return new Promise((resolve, reject) => {
    if (!navigator.geolocation) return reject(new Error('Thiết bị không hỗ trợ vị trí.'));
    navigator.geolocation.getCurrentPosition(
      ({ coords }) => {
        if (!Number.isFinite(coords.accuracy) || coords.accuracy > 35) {
          reject(new Error('Độ chính xác vị trí chưa đạt 35m; hãy thử lại ngoài trời.'));
        } else resolve({ currentLat: coords.latitude, currentLng: coords.longitude });
      },
      () => reject(new Error('Không lấy được vị trí thiết bị. Hãy bật quyền vị trí và thử lại.')),
      { enableHighAccuracy: true, timeout: 15000, maximumAge: 0 }
    );
  });
}
