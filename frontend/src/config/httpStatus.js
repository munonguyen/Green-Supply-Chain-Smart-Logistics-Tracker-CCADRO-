export const httpStatuses = {
  400: {
    title: 'Yêu cầu chưa hợp lệ',
    detail: 'Máy chủ chưa đọc được yêu cầu vừa gửi.',
    guidance: 'Kiểm tra thông tin bắt buộc và định dạng ngày, số hoặc mã trước khi gửi lại.'
  },
  401: {
    title: 'Cần xác thực tài khoản',
    detail: 'Yêu cầu này cần một phiên đăng nhập hợp lệ.',
    guidance: 'Đăng nhập bằng tài khoản dùng cho công việc này rồi mở lại màn hình cần truy cập.'
  },
  403: {
    title: 'Tài khoản chưa có quyền',
    detail: 'Quyền hiện tại của tài khoản chưa cho phép thao tác này.',
    guidance: 'Kiểm tra tài khoản đang dùng. Nếu cần thêm quyền, liên hệ người quản trị đơn vị.'
  },
  404: {
    title: 'Không tìm thấy nội dung',
    detail: 'Nội dung bạn yêu cầu hiện không có tại địa chỉ này.',
    guidance: 'Kiểm tra lại đường dẫn hoặc mã tra cứu. Bạn cũng có thể tìm lại từ danh sách.'
  },
  408: {
    title: 'Yêu cầu đã hết thời gian',
    detail: 'Máy chủ đã hết thời gian chờ nhận yêu cầu.',
    guidance: 'Kiểm tra kết nối. Nếu vừa gửi một thay đổi, hãy đối chiếu bản ghi trước khi gửi lại.'
  },
  409: {
    title: 'Dữ liệu đang xung đột',
    detail: 'Thao tác vừa gửi xung đột với trạng thái hiện tại của bản ghi.',
    guidance: 'Kiểm tra mã trùng và đối chiếu phiên bản mới nhất trước khi lưu lại.'
  },
  413: {
    title: 'Dữ liệu gửi lên quá lớn',
    detail: 'Dung lượng yêu cầu vượt giới hạn máy chủ chấp nhận.',
    guidance: 'Giảm dung lượng tệp đính kèm hoặc số lượng mục gửi cùng lúc.'
  },
  422: {
    title: 'Cần điều chỉnh thông tin',
    detail: 'Máy chủ đã đọc được yêu cầu nhưng dữ liệu chưa đáp ứng điều kiện xử lý.',
    guidance: 'Kiểm tra giá trị và các điều kiện nghiệp vụ của biểu mẫu trước khi gửi lại.'
  },
  429: {
    title: 'Có quá nhiều yêu cầu',
    detail: 'Số yêu cầu gửi trong khoảng thời gian vừa qua đã vượt giới hạn.',
    guidance: 'Tạm dừng thao tác trong giây lát rồi thử lại một lần.'
  },
  500: {
    title: 'Máy chủ gặp sự cố',
    detail: 'Máy chủ gặp lỗi khi xử lý yêu cầu vừa rồi.',
    guidance: 'Nếu vừa lưu dữ liệu, hãy kiểm tra bản ghi trước khi gửi lại để tránh tạo trùng.'
  },
  502: {
    title: 'Phản hồi dịch vụ bị lỗi',
    detail: 'Cổng kết nối nhận được phản hồi không hợp lệ từ dịch vụ xử lý.',
    guidance: 'Mở lại dữ liệu sau ít phút. Nếu vừa gửi thay đổi, kiểm tra kết quả trước khi thử lại.'
  },
  503: {
    title: 'Dịch vụ tạm gián đoạn',
    detail: 'Dịch vụ hiện chưa thể tiếp nhận yêu cầu.',
    guidance: 'Quay lại sau ít phút. Nếu công việc đang gấp, hãy gửi báo cáo kèm thao tác đang thực hiện.'
  },
  504: {
    title: 'Dịch vụ phản hồi quá chậm',
    detail: 'Cổng kết nối đã hết thời gian chờ dịch vụ xử lý phản hồi.',
    guidance: 'Kiểm tra trạng thái bản ghi trước khi gửi lại. Thao tác trước đó có thể vẫn đang được xử lý.'
  }
};

export function getHttpStatus(code) {
  return Object.hasOwn(httpStatuses, code) ? httpStatuses[code] : undefined;
}

// Retry-After may contain delay-seconds or an HTTP-date.
export function retryAfterTime(value, now = Date.now()) {
  if (!value?.trim()) return null;
  const header = value.trim();
  const time = /^\d+$/.test(header) ? now + Number(header) * 1000
    : /^[A-Za-z]/.test(header) ? Date.parse(header) : NaN;
  return time > now && Number.isFinite(new Date(time).getTime()) ? time : null;
}
