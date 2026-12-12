# Kết quả kiểm tra MySQL — 12/12/2026

Đã kiểm tra trên dữ liệu tổng hợp, MySQL 8.4 riêng, Redis và các JVM thật. Không tự thay đổi database đang vận hành.

| Phần | Kết quả |
|---|---|
| Backend toàn reactor | 355 trường hợp; lượt toàn reactor đạt 342 và bỏ qua 13 ca MySQL cần bật biến môi trường. Sau đó 13 ca này (11 kho, 2 kiểu dữ liệu/tọa độ) được bật và đều đạt trên MySQL thật. Đây là các lượt riêng, không mô tả thành một lượt toàn reactor không skip. |
| Chat | 20/20, gồm 9 integration MySQL: quyền, pagination/read/reaction/preferences, optimistic version, transaction rollback và 12 yêu cầu tin giống nhau đồng thời chỉ lưu một tin |
| Workflow Gateway/IAM/SQL | **92/92** với 7 JVM; gồm 12 đặt đơn đồng thời → 1 vận đơn, fingerprint khác → 409, lỗi tạo đơn rollback request claim, dữ liệu loại hàng/lịch/ghi chú/yêu cầu xe đọc lại đúng từ API và SQL; checklist, phân công, GPS quay về, giao hàng, đóng chu kỳ và sửa CO₂ không cộng trùng |
| Import lịch sử Chat | **6/6**: dry run không ghi, FK sai bị chặn, rollback toàn bộ, đọc lại fingerprint từng bảng khớp, kết nối mới đọc được dữ liệu và từ chối ghi đè khi chạy lại |
| Nghiệp vụ đầy đủ | **21/21** qua 12 JVM: IAM, routing, phân công, GPS, carbon thiếu căn cứ bị chặn và thanh toán sandbox có chữ ký/idempotency |
| Chat qua Gateway | **11/11**: polling/WebSocket, giới hạn thành viên, ticket/Origin, gửi lại tin, reconnect và thu hồi phiên |
| Trình duyệt | **6/6**: làm mất phản hồi sau khi DB đã commit, báo chưa xác nhận, reload và gửi lại đúng key/payload/ID; kiểm tra SQL chỉ có một đơn; không gọi tạo container/thanh toán/hợp đồng từ đặt đơn |
| Frontend | Lint đạt, **277/277** test và build đạt |
| Nâng schema | Flyway V001–V008 rồi V009–V011 đạt; fingerprint dữ liệu của 98 bảng cũ không thay đổi trong fixture, có xe sentinel; bảng shipment cũ trống trong fixture này |
| Sao lưu/khôi phục | SQL dump mã hóa AES-256-GCM, giải mã và phục hồi vào schema riêng; đối chiếu đủ **106 bảng / 343 hàng**, khớp fingerprint; 3,516 giây trong fixture cục bộ |

## Các lỗi đã sửa từ chạy thử giao diện

- Booking không còn bỏ qua lỗi bằng `Promise.allSettled`, tự ghi local shipment đang chạy hoặc chờ Payment rồi mới báo kết quả. Chỉ server ID xác nhận lưu; request chưa rõ kết quả được gửi lại nguyên key/payload.
- Màn live không còn công bố “Thực tế WTW”, mức giảm và giá thanh toán tự tính. Bản đồ chỉ là tuyến dự kiến; CO₂ sau chuyến từ báo cáo TTW.
- Trường loại hàng/lịch dự kiến trước đây nhận ở API nhưng chưa map entity đã có cột SQL và mapping request/entity/response. API giới hạn độ dài, độ chính xác khối lượng và tọa độ trước khi ghi.
- Trang tài xế tải lại kết quả nhiên liệu hiện hành sau reload; không hiện lại bản đã bị supersede khi bản mới bị BLOCKED.
- Thông báo tài xế không còn suy ra “không có chuyến” chỉ vì thiếu container. Form đăng ký doanh nghiệp ở tab hồ sơ, không che báo cáo.

Một lượt nghiệp vụ đầy đủ ban đầu không hợp lệ vì JAR được build lại khi JVM cũ đang chạy (class-loading failure). Đã restart Shipment bằng JAR cuối rồi chạy lại đạt 21/21. Đây không phải kết quả lỗi được bỏ qua để tính pass; bằng chứng được thay bằng lượt chạy lại nhất quán.

## Bằng chứng và cách chạy lại

- `scripts/verify-simple-carbon.py` → `docs/simplification/evidence/simple-carbon.json`.
- `scripts/verify-chat-sql-import.py` → `docs/simplification/evidence/mysql-chat-import.json`.
- `scripts/verify-booking-ui.py`: cần frontend 5173 và real-stack fixture, Playwright Python/Chromium; đầu ra mặc định `/tmp/verdant-booking-ui`.
- `infra/gateway/business-e2e.py`, `chat-e2e.mjs`, `database-restore.py` → JSON trong `docs/gateway/evidence`.
- Workflow `core-roles.yml` đã bật các test MySQL/kho/Chat và Redis, tạo lại kết quả theo mỗi commit; không dùng JSON pass kế thừa.

Các giới hạn: kiểm tra trên một máy và dữ liệu tổng hợp, không xác nhận mọi input/hạ tầng đều đúng tuyệt đối; không có đo kiểm CO₂ ngoài thực địa, settlement nhà cung cấp thật hoặc khôi phục khác vùng. Giữ PR draft, chưa tự merge/deploy hoặc chuyển dữ liệu thật. Hướng dẫn migration và bản đồ nhánh ở [MYSQL_ONLY_VI.md](MYSQL_ONLY_VI.md).
