# Kiến trúc hiện hành và quyết định mở rộng

Đối chiếu ngày 14/12/2026, nhánh `fix/workflow-ui-and-capacity-controls`. Các tài liệu đề xuất PostgreSQL/PostGIS/database-per-service trước đây là lịch sử thiết kế; không phải cấu hình MySQL hiện chạy.

```mermaid
flowchart LR
  UI[React: Admin / Điều hành / Kiểm duyệt / Tài xế / Khách hàng] --> GW[API Gateway: xác thực, quyền, quota, bulkhead]
  GW <--> R[(Redis: token bucket và thu hồi phiên)]
  GW --> S[11 service nghiệp vụ Spring Boot]
  S <--> DB[(MySQL primary: schema dùng chung)]
  S --> K[Kafka: event / consumer]
  K --> S
  E[Eureka] -. đăng ký / khám phá .- S
  E -. khám phá .- GW
```

11 service: Identity, Asset, Shipment, Routing, Tracking, Carbon, Incident, Notification, Payment, Hub Shipper và Chat. Gateway/Eureka là hạ tầng bổ sung. Các thư viện `database-core`, `pagination-core`, `observability-core`, `energy-core` không phải service riêng.

Năm role trung tâm là ADMIN, OPERATOR, REVIEWER, DRIVER và CUSTOMER. Profile cũ vẫn có nhánh tương thích; không gọi đây là đã xóa tất cả role cũ khỏi DB. Luồng cấp tài khoản trung tâm chỉ chọn năm role, còn tuyển dụng/hub có dữ liệu nghề nghiệp được giữ tương thích.

## Nơi giữ tính đúng

- MySQL primary là nguồn dữ liệu nghiệp vụ. Hiện nhiều service dùng cùng schema và còn JOIN/FK xuyên nghiệp vụ; đây chưa phải database-per-service độc lập. Không đặt replica vào datasource `readOnly` chỉ vì transaction là read-only.
- Tạo vận đơn có idempotency theo khách; điều phối, phục hồi, tài nguyên xe/tài xế, giao nhận, COD, thanh toán và carbon có guard/transaction theo các service hiện có. Kịch bản `scripts/verify-simple-carbon.py --business-guards` kiểm tra các đường này bằng dữ liệu tổng hợp.
- Hồ sơ tuyển dụng đi đúng vòng; khóa hồ sơ ngăn tiếp nhận hai lần. Xử lý đánh giá có version và audit trong transaction. UI live không thay backend lỗi bằng kết quả demo hoặc tự điền số liệu tài xế không có nguồn.
- Redis quota dùng thời gian Redis và Lua nguyên tử, có TTL. Đọc, ghi, kiểm duyệt, telemetry, đăng nhập và careers tách ngân sách. IP từ proxy chỉ được tin khi thuộc danh sách cấu hình; quyền principal chỉ được xác lập sau xác thực.
- Quota là kiểm soát số request HTTP, không phải giới hạn tổng số user, cam kết throughput, khóa tài khoản hoặc giới hạn message WebSocket/Socket.IO. Body cap, bulkhead, kiểm tra quyền, lockout và giới hạn DB vẫn có trách nhiệm riêng.
- Kafka/outbox/inbox giữ vai trò bất đồng bộ và khử trùng theo nghiệp vụ. Không tuyên bố exactly-once toàn hệ thống hoặc đo chính xác CO₂e từ kiểm thử phần mềm.

## Sharding và replication

**Chưa triển khai sharding MySQL hoặc định tuyến đọc sang read replica.** Bằng chứng tải trước đây còn lỗi burst/search; cần xử lý truy vấn và xác định bottleneck trước khi thêm hạ tầng. Phân mảnh hiện tại sẽ làm phức tạp JOIN, FK, unique và transaction xuyên domain. Replica có độ trễ cũng không thích hợp cho quyền, cấp tài khoản, điều phối, thanh toán và đọc ngay sau ghi.

Replica ứng dụng Gateway phù hợp hơn cho thử nghiệm ban đầu: không giữ quota riêng trong RAM; các instance dùng chung Redis. Lượt kiểm tra hai tiến trình Gateway cùng Redis chỉ chứng minh tính chia sẻ quota trên một máy, không chứng minh HA hoặc chịu lỗi giữa các failure domain. Không giữ tiến trình Gateway thử thứ hai sau khi kết thúc.

Kafka demo một broker giữ RF=1. Khi thực sự có ba broker trên các failure domain độc lập, mới thí điểm RF=3/minISR=2/acks=all và kiểm tra mất broker, lag, retry/DLT. Redis/MySQL HA cũng cần RPO/RTO, kiểm tra failover và restore; replication không thay thế backup.

Mặc định pool trong dự án tối đa 6/service: 11 × 6 = 66 kết nối; nhân đôi toàn bộ service thành 132, gần giới hạn 151 của MySQL máy thử và chưa tính kết nối khác. Phải tính lại ngân sách, không chỉ tăng `replicas`. Phiên Cloud demo có cấu hình pool riêng; ghi đúng cấu hình khi đo.

Kế hoạch và kết quả cụ thể: [UI, nghiệp vụ và kiểm soát tải](performance/UI_WORKFLOW_CAPACITY_PLAN_VI.md). Bản đồ nghiệp vụ cập nhật: [sáu sơ đồ](flows/index.html).
