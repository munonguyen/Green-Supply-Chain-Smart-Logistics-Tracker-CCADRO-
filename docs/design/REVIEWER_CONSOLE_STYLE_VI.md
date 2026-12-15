# Đồng bộ giao diện Reviewer với console nội bộ

Reviewer ở `/review` dùng cùng `ConsoleLayout`, `Sidebar`, `Header` và `ThemeProvider` với Admin/Điều hành. Không còn header riêng, bộ màu riêng hoặc ép theme sáng. Các thay đổi tiếp nối PR #14, không đổi API hoặc quyền backend.

- Sidebar/header, độ rộng vùng nội dung, font, khoảng cách, card và cơ chế menu mobile dùng layout chung.
- Nút, input, select và badge chất lượng dùng các component trong `shared/components/ui/Controls`.
- Màu còn lại lấy từ design token chung, đáp ứng cả theme sáng/tối đã lưu. Form thẩm định tiếp tục dùng component tuyển dụng chung; modal nhận đúng theme của console.
- Sidebar Reviewer chỉ có công việc kiểm duyệt. Header Reviewer có tài khoản, đổi theme và cài đặt; không hiện chat/cảnh báo/command finder điều phối, không gọi API thông báo hoặc mở stream ngoài quyền.
- Admin vẫn giữ menu và công cụ Admin khi truy cập `/review`. Thứ tự thẩm định, version khi xử lý đánh giá, validation và dữ liệu đã lưu không đổi.

## Hình ảnh

![Reviewer sáng trên desktop](images/reviewer-console-light.png)

![Reviewer tối trên desktop](images/reviewer-console-dark.png)

![Reviewer trên mobile](images/reviewer-console-mobile.png)

## Kiểm tra

Đã đạt 148 kiểm tra bố cục/theme/quyền trên browser và 6 kiểm tra bổ sung với form đang xử lý (không gửi thao tác ghi). Bằng chứng browser nằm ở [reviewer-console-verification.json](reviewer-console-verification.json): so sánh màu shell/header/sidebar với Điều hành, hai tab nghiệp vụ, theme sáng/tối, kích thước 1440/768/390/320 px, điều hướng mobile và các request ngoài quyền. Dữ liệu/tài khoản là dữ liệu tổng hợp; WebKit Linux không được coi là Safari macOS.

Bằng chứng form: [reviewer-form-verification.json](reviewer-form-verification.json).

Test `ReviewerConsole.test.jsx` kiểm tra ranh giới quyền khi dùng chrome chung; các test Reviewer hiện có giữ kiểm tra xử lý, đóng phản hồi và xung đột phiên bản. ESLint, toàn bộ 316 test trong 72 tệp và production build đạt sau thay đổi; còn cảnh báo kích thước chunk hiện có. Lượt kiểm tra đầu chạy cùng lúc khởi động 13 JVM có hai ca hết thời gian chờ; lượt regression sau khi dịch vụ sẵn sàng đạt đủ, không tăng timeout kiểm thử.

Cấu hình khởi động mẫu cũng được đồng bộ với token bucket hiện hành: auth refill 30/phút, burst 15. Nếu đã có `.env` cũ dùng `GATEWAY_AUTH_REQUESTS=5`, cần cập nhật cả refill/burst nhất quán theo `.env.example`; không tắt kiểm tra cấu hình để che lỗi.
