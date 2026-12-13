# Bằng chứng kiểm tra của bộ flow

Nhánh: `fix/business-workflows-and-flow-docs`; [PR #7](https://github.com/munonguyen/Green-Supply-Chain-Smart-Logistics-Tracker-CCADRO-/pull/7), base PR #6. Giữ ngày commit thực tế; không hồi tố lịch sử từ tháng 6.

Lượt cục bộ dùng MySQL 8.4 với schema tổng hợp riêng `hub_workflow_test_20261213`, áp dụng V001–V012. Không chạy migration lên dữ liệu vận hành. Các fixture thử hub được tạo và dọn theo hub test riêng.

- 8 integration test Hub chạy repository, transaction và khóa InnoDB thật: POD đồng thời/retry không cộng trùng hoặc mất số dư; yêu cầu tiền mặt chưa xóa nợ; người gửi không tự xác nhận; hai xác nhận đồng thời chỉ trừ một lần; tiền phát sinh sau yêu cầu không mất; QR chờ đối soát; đóng ca/telemetry/profile không đi tắt; phạm vi hub; giới hạn xuất trạm/check-in/OTP; loại POD cũ, kết ca rỗng không tái đối soát POD lịch sử; chỉ Điều hành nhận hàng hoàn; MockMvc qua controller xác nhận ghi đúng DB.
- Test JSON bảo đảm OTP không xuất hiện trong response; vẫn có cờ `requiresRecipientOtp`. Đây không phải tích hợp phát OTP qua SMS tới người nhận.
- Gateway có kiểm tra core OPERATOR/DRIVER được đi tới hub, CUSTOMER bị chặn; phân quyền object/hub tiếp tục kiểm tra ở service.
- Frontend có kiểm tra API từ chối không refresh/không báo thành công, hiểu đúng envelope hub, pending COD, lỗi tải lại sau lưu, xác nhận độc lập thất bại và POD live không có ảnh mẫu/OTP lộ sẵn.
- Kiểm tra sơ đồ xác minh source file tồn tại, ID/edge hợp lệ và SHA-256 của 10 ảnh PNG/SVG. Đã đọc trực quan các ảnh tổng quan và COD; không dùng ảnh để thay thế kết quả test.

Số test/CI cuối cùng xem workflow **Core roles and logistics carbon checks** trên đúng head của PR #7 và artifact `core-role-tests`, `development-setup`. Các test SQL chỉ chạy khi có biến opt-in; CI cấp MySQL và bật các biến này. Kết quả mốc PR #5/#6 nằm trong tài liệu readiness, không thay cho lượt chạy nhánh mới.

Không suy ra độ chính xác CO₂e, settlement PayOS/ngân hàng, giao nhận email Inbox, chất lượng GPS, xác thực ảnh/chữ ký hay SLA từ các bài kiểm thử phần mềm. Các cổng nghiệm thu thật vẫn được tô vàng/nêu giới hạn trong hình và README.

Lượt cục bộ cuối: **21/21 test hub, 0 skip** (8 integration MySQL/HTTP); **40/40 Gateway, 0 skip** với Redis; **287/287 frontend**, lint và build đạt. Viewer HTML được thử bằng Chromium trên loopback: 5 tab, đổi SVG hiện hành, zoom 130%, link mã nguồn và không có lỗi JavaScript. Số tổng kiểm tra toàn repo vẫn lấy từ CI trên head cuối, không cộng dồn các lượt chạy cục bộ.

Workspace có thêm bài kiểm tra SQL hai hub: Điều hành nhận đúng inbound của hub mình, tài xế không nhận danh sách inbound hoặc ví shipper khác. Test UI OPERATOR đọc đúng envelope `data` mà không cần gọi danh sách Asset toàn cục.

CI phát hiện smoke cũ cố định V011 sau khi schema đã lên V012, trong khi 13 JVM đã khởi động và các probe khác đạt. Đã sửa smoke so phiên bản DB với migration mới nhất trong source (không chấp nhận schema cũ hoặc mới hơn source); bổ sung test hồi quy và chạy lại CI trên commit sửa. Không đánh dấu lượt CI thất bại này là đạt.
