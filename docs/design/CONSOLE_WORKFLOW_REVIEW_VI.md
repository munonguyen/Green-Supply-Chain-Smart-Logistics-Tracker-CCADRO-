# Giao diện điều hành và kiểm tra luồng

Đợt sửa ngày 14/12/2026 trên nhánh `fix/workflow-ui-and-capacity-controls`, tiếp nối PR #13. Giữ 11 service nghiệp vụ và năm role trung tâm; không gộp backend hoặc đưa thêm role vào đợt này.

## Bố cục đã sửa

Console dùng nền sáng mặc định, thanh điều hướng gọn, tiêu đề theo công việc, biểu mẫu dễ đọc và bảng trong vùng cuộn riêng. Lựa chọn theme sáng/tối đã lưu vẫn được giữ. Công việc cần xử lý nằm trước bản đồ; bản đồ chỉ được mount khi người dùng mở.

| Trước | Sau |
|---|---|
| Hero lớn và bản đồ đẩy bảng xuống dưới | Tiêu đề gọn, KPI và bảng công việc xuất hiện trước |
| Nhãn dài, nhiều thuật ngữ kỹ thuật | Nhãn ngắn theo vai trò và công việc |
| Lỗi/rỗng dễ lẫn với dữ liệu mẫu | Loading, empty, error và thời gian chờ quota riêng |
| Hồ sơ tài xế thiếu dữ liệu bị điền số mẫu | Live chỉ dùng dữ liệu API, ghi rõ phần chưa cung cấp |

![Giao diện trước](images/console-before.png)

![Giao diện desktop sau](images/console-desktop.png)

![Giao diện mobile sau](images/console-mobile.png)

Các ảnh dùng dữ liệu tổng hợp. Phạm vi là console điều hành/admin, vận đơn, kiểm duyệt/tuyển dụng và danh sách/hộp thoại tài xế live của khách hàng. Không khẳng định mọi trang legacy/public đều đã được thiết kế lại.

## Những lỗi luồng đã sửa

1. Backend tuyển dụng từng cho nhảy bước hoặc tiếp nhận trước thẩm định: kiểm tra thứ tự tại service/validator; UI chỉ cho bước hiện tại hoặc tiếp theo. Tài xế vẫn cần lái thử đạt.
2. Đăng nhập sai đồng thời có thể mất số lần thử: khóa hàng User trong transaction xác thực; kiểm chứng năm lần sai đồng thời đều lưu đủ và tài khoản bị khóa, kể cả khi trộn username/email và chữ hoa/thường.
3. Careers từng tạo biên nhận local sau lỗi server: fallback chỉ còn ở demo rõ ràng, phiên thật hiện lỗi và cho thử lại theo cooldown.
4. Khách xem tài xế nhận `id` từ API nhưng thao tác cũ yêu cầu `backendId`: màn hình live dùng ID thật, chỉ báo gửi đánh giá thành công sau phản hồi server. Không tự gán số chuyến, điểm, giấy tờ hoặc thông tin cá nhân không có nguồn.
5. Khi đọc bị giới hạn, UI giữ thời gian chờ; thao tác ghi không tự chạy lại. Ghi đánh giá có kết quả không rõ do lỗi mạng/5xx yêu cầu tải lại đối chiếu trước.

Kiểm chứng browser: 54 kiểm tra Chromium/WebKit, desktop 1440 px, mobile 390/320 px, phiên API thật. Không coi WebKit Linux là chứng nhận Safari macOS. Unit/component test kiểm tra cả các nhánh lỗi không gây fallback demo hoặc gửi POST lặp.

Xem [kế hoạch và kết quả kiểm soát tải](../performance/UI_WORKFLOW_CAPACITY_PLAN_VI.md), [kiến trúc hiện hành](../ARCHITECTURE_CURRENT_VI.md) và [sáu sơ đồ nghiệp vụ](../flows/index.html). Các test phần mềm dùng dữ liệu tổng hợp, không chứng minh độ chính xác CO₂e ngoài thực địa hoặc sự hoàn chỉnh của mọi tích hợp production.
