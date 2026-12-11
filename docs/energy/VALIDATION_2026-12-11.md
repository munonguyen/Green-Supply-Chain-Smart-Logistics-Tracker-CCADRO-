# Kết quả kiểm tra cục bộ — 2026-12-11

Môi trường cô lập, JDK 17, MySQL 8.4, Redis 7 và dữ liệu tổng hợp. Không dùng dữ liệu xe thật hoặc hệ số sản xuất.

| Kiểm tra | Kết quả |
|---|---|
| Flyway V001–V008 trên schema mới `carbon_ledger_test_ci` | PASS |
| `mvn -pl carbon-service,api-gateway -am verify` | 94 cases: 92 PASS, 2 SKIP, không lỗi |
| Carbon Service | 31/31 PASS; gồm 20 test MySQL với transaction proxy và HTTP contracts |
| Gateway | 40/40 PASS, gồm Redis thật và phân quyền sổ mới |
| Frontend ESLint | PASS |
| Frontend Vitest | 266/266 PASS, 59 files |
| Frontend production build | PASS; cảnh báo bundle lớn có sẵn |
| Ứng dụng Carbon đóng gói + MySQL qua HTTP | 13/13 PASS; evidence JSON đi kèm |

Hai test bị bỏ qua thuộc database-core vì không cấu hình bộ fixture `MYSQL_TEST_URL` của module đó. Không có test Carbon/MySQL nào bị bỏ qua. Kiểm tra này chỉ chạy các module bị ảnh hưởng và dependency của chúng, không thay thế toàn bộ kiểm thử tích hợp của mọi microservice.

Các tình huống trọng tâm: toàn chu kỳ có tải/rỗng; phụ trợ đã nằm trong tổng hoặc đo riêng; TTW CO₂ khác CO₂e; thiếu WTT; điện có phát thải nguồn; độc lập người nộp/người duyệt; sai đơn vị; khoảng đo hở; nguồn chưa duyệt; sửa/thu hồi chứng từ; retry; chốt đồng thời; cùng xe hai chuyến chồng thời gian; tranh chấp duyệt nhiên liệu và công bố sổ; trigger bất biến; giữ số thập phân và hash; tính lại lịch sử.

Smoke HTTP dùng JVM Spring Boot/JPA/JDBC thật và MySQL. Danh tính được mô phỏng bằng header tin cậy trên loopback, hoàn tất Tracking được mô phỏng bằng SQL fixture. Không kiểm thử CAN/FMS/công tơ, IAM/Gateway từ đầu đến cuối, độ chính xác thực địa hoặc chứng nhận ISO/GLEC. Runner tự dừng JVM sau kiểm tra.

Tái chạy bằng workflow `Reconciled carbon ledger` và các lệnh trong `RECONCILED_CARBON_LEDGER_VI.md`. Artifact CI mới là kết quả gắn với SHA của nhánh PR; tài liệu này ghi lại lần kiểm tra cục bộ.
