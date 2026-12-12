# Kiểm tra bản MVP ba microservices

Kiểm tra cục bộ ngày 2026-12-12, với dữ liệu Synthetic và MySQL 8.4 riêng:

| Kiểm tra | Kết quả |
|---|---|
| Maven verify, ba app và thư viện common | PASS, 6 unit test |
| HTTP thực qua Gateway, ba JVM và ba schema | PASS, 11 tình huống |
| Tài khoản Logistics truy cập schema Auth | Bị từ chối đúng quyền |
| Dừng Carbon, tiếp tục đọc Logistics | PASS; Carbon trả 503, không tự bịa dữ liệu |
| Khởi động lại Carbon | PASS; dữ liệu duyệt còn trong schema riêng |
| Frontend lint | PASS |
| Frontend | PASS, 8 test |
| Frontend build | PASS |
| Docker Compose config và shell init DB | PASS |

Các tình huống HTTP gồm: đầy đủ chu kỳ, chạy rỗng sau giao, quyền theo chủ đơn/tài xế, giả header role, CSRF, vượt tải, hai yêu cầu gán cùng xe hoặc cùng tài xế, sai thứ tự trạng thái, cân bằng bồn không hợp lệ, duyệt khác vai trò, sửa nhiên liệu và hai yêu cầu duyệt đồng thời.

Chạy lại bằng các lệnh trong README. Runner tạo và xóa đúng schema/tài khoản thử có tên ngẫu nhiên, đồng thời chỉ dừng các JVM nó tạo. Không dùng dữ liệu hoặc thiết bị xe thật.

Local chạy ba JAR thật và kiểm tra cấu hình Compose. Workflow `MVP microservices checks` còn build image, khởi động cả ba service bằng Compose và chạy `scripts/smoke.py` để kiểm tra giao diện đóng gói/API. Xem kết quả CI gắn với SHA của PR cho trạng thái Docker cuối cùng.

Đây là kiểm tra tính đúng của phần mềm trên dữ liệu tổng hợp, không chứng minh độ chính xác CO₂ thực địa hoặc mức sẵn sàng production.
