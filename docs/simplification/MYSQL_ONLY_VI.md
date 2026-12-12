# MySQL và quy trình ghi dữ liệu

Nhánh hiện hành: `simplify/core-roles-keep-services`, PR #5. Giữ các microservices chính và bốn vai trò ADMIN, OPERATOR, DRIVER, CUSTOMER. Tất cả dữ liệu nghiệp vụ bền vững dùng **MySQL 8.4**; Chat đã chuyển từ MongoDB sang SQL. Redis vẫn phục vụ cache, quota và thu hồi token; Kafka chuyển sự kiện, không thay thế bảng nghiệp vụ.

## Luồng chính và nơi lưu

| Thao tác | Service xử lý | Bảng chính | Quy tắc ghi |
|---|---|---|---|
| Tài khoản/phân quyền | Identity | users, roles, user_roles, user_sessions | Xác thực máy chủ, cập nhật quyền/thu hồi phiên |
| Khách đặt đơn | Shipment | shipment_booking_request, shipment | Khóa theo customer + request key; lưu fingerprint và vận đơn trong cùng transaction. Retry cùng nội dung trả đơn đã lưu; khác nội dung 409. Lỗi giữa chừng rollback cả hai. |
| Chốt tuyến | Routing | route_candidate, route_decision, route_version | Lưu tuyến đã chọn, không ghi dự báo thành GPS/nhiên liệu thực tế |
| Phân công | Shipment/Tracking | dispatch_order, trip, shipment, driver, vehicle, outbox_event | Giữ cơ chế reservation và đối soát cùng dispatch code khi kết quả gọi liên service chưa rõ; không có transaction SQL toàn hệ thống |
| Checklist/xuất phát | Asset/Tracking | pre_trip_inspection, trip | Tài xế được giao, đủ kiểm tra trước xuất phát |
| Giao hàng | Carbon/Asset | proof_of_delivery, container, trip, shipment | DELIVERED; xe/tài xế còn bận, chưa hoàn thành chu kỳ |
| Đóng cả chuyến | Tracking | trip, shipment, driver, vehicle | Khóa chuyến, kiểm tra km rỗng ≤ tổng, đồng bộ COMPLETED và giải phóng nguồn lực cùng transaction. Km khai riêng GPS. |
| Ước tính CO₂ | Carbon | emission_calculation | Nhiên liệu khai báo × hệ số diesel tham khảo; lưu nguồn/phiên bản. Tính lại giữ lịch sử, một kết quả hiện hành/chuyến. |
| Chat | Chat | chat_conversation/member/message/message_read/reaction/preference/socket_session | SQL có tham số, FK/PK, transaction phòng+thành viên và tin+read-state, optimistic version khi mời thành viên |
| Kho/hub/thanh toán/thông báo | Các service hiện có | warehouse_*, hub_*, payment_*, outbox_event… | Giữ các module hiện có trên MySQL; không biến bản demo thành xác nhận đã tích hợp nhà cung cấp thật |

Giao diện đặt vận đơn chỉ gửi một yêu cầu tạo đơn; không tự tạo container, trạng thái đang chạy, hóa đơn, hợp đồng, GPS/IoT hoặc kết quả carbon. Các nghiệp vụ đó vẫn có service/màn hình riêng. Live booking không còn các lựa chọn mô phỏng chưa có luồng lưu/xử lý phía máy chủ (IoT, chiến lược Pareto của khách, phương thức thanh toán); yêu cầu loại xe/container được lưu để Điều hành xác nhận. Chỉ phản hồi có ID từ máy chủ mới được coi là đã lưu. Lỗi mạng giữ bản nháp yêu cầu trong **sessionStorage theo username** để gửi lại cùng key và cùng payload, kể cả reload; đây không phải bản ghi vận đơn. Không có cơ chế tự retry ghi âm thầm.

Màn báo cáo tải trực tiếp từ API có kiểm tra chủ đơn. Màn tài xế đọc lại kết quả nhiên liệu hiện hành từ DB khi mở lại chuyến. Dự báo trước chuyến phải có nhãn mô hình, không được gọi “Thực tế WTW”.

## Migration

Dùng `scripts/database/migrate.sh` (Flyway) hoặc `scripts/setup.sh` cho cài mới. Không sửa checksum V001–V008 đã áp dụng. Thêm:

- **V009__chat_mysql.sql:** bảy bảng Chat, khóa ngoại và index timeline.
- **V010__shipment_booking_idempotency.sql:** request key theo khách, fingerprint và liên kết vận đơn.
- **V011__shipment_booking_details.sql:** lưu loại hàng, tính nguy hiểm, lịch dự kiến, ghi chú và yêu cầu xe; ánh xạ cả request/entity/response để không mất dữ liệu.

Chạy migration bằng tài khoản DDL trước khi chạy JAR mới. Tất cả app dùng cùng DB_* như hiện tại; không cần đổi sang SQL Server, không thêm service. JAR Chat mới kiểm tra readiness bằng MySQL, không còn Mongo. Các truy vấn JDBC dùng tham số, `created_at` UTC microsecond và collation phân biệt định danh.

V008 đơn giản của nhánh này **khác V008 ledger ở PR #3**. Không áp dụng cả hai. Nếu DB đã áp dụng V008 từ PR #3, dừng lại để lập migration chuyển đổi riêng từ schema thực tế; không chạy Flyway repair để bỏ qua khác biệt.

## Chuyển lịch sử Chat cũ

Đã cung cấp công cụ chuyển từ bản export, không tự xóa Mongo/volume hoặc ghi vào dữ liệu đang vận hành. Quy trình:

1. Sao lưu SQL và Mongo cũ. Dừng Chat cũ và các writer Chat, tạm ngưng gửi tin; không chạy đồng thời writer cũ/mới.
2. Trên máy có Mongo cũ, export `conversations`, `messages`, `preferences` thành `conversations.json`, `messages.json`, `preferences.json` bằng `mongoexport` (JSON lines hoặc `--jsonArray`). Dùng đúng database cũ; giữ file export riêng vì có nội dung hội thoại. Không xuất phiên socket/token.
3. Áp dụng V009–V011 vào MySQL. Các bảng Chat phải trống; tool từ chối ghi đè lịch sử đã có.
4. Cài client Python bằng `scripts/workflow-test-requirements.txt`, nạp MYSQL_HOST/PORT/USER/PASSWORD và chạy:

```bash
python3 scripts/import-chat-mongo-to-mysql.py --source /private/chat-export --database YOUR_TARGET_SCHEMA
python3 scripts/import-chat-mongo-to-mysql.py --source /private/chat-export --database YOUR_TARGET_SCHEMA --apply
```

Tool giữ string ID, owner/members/version, nội dung, metadata, read-state, reaction, pin/mute và thời gian UTC. Bỏ `_class` của Mongo, không chuyển phiên socket cũ. Toàn bộ import là một transaction: FK/duplicate/fingerprint sai thì rollback. Sau INSERT, tool đọc lại **từng bảng**, so sánh SHA-256 trên các trường API đã chuẩn hóa trước commit; đầu ra chỉ có count/hash, không có nội dung tin/token/password. Chạy lại sau thành công sẽ bị từ chối thay vì nhân đôi.

5. Khởi động Chat mới; đăng nhập lại, kiểm tra phòng/lịch sử/phân trang/read/reaction/pin/mute và thử gửi tin mới. Giữ bản sao cũ đến khi đối soát xong. Nếu hệ thống đã nhận tin mới trong SQL, không chuyển kết nối ngược về Mongo rồi bỏ qua số mới; dừng writer và đối soát phần chênh lệch trước khi rollback.

Các import test dùng export tổng hợp, không thay thế bước đối soát database thực của bạn.

## SQL để tự kiểm tra

Có thể mở schema bằng MySQL Workbench. Đây là các truy vấn chỉ đọc:

```sql
-- Yêu cầu đã lưu phải có vận đơn liên kết; không có claim dở dang sau commit.
SELECT customer_id, request_key, shipment_id
FROM shipment_booking_request WHERE shipment_id IS NULL;

-- Trạng thái vận đơn/chuyến và nguồn lực.
SELECT t.id, t.status AS trip_status, s.status AS shipment_status,
       v.status AS vehicle_status, d.status AS driver_status,
       t.declared_distance_km, t.empty_running_distance_km, t.actual_distance_meters
FROM trip t JOIN shipment s ON s.id=t.shipment_id
JOIN vehicle v ON v.id=t.vehicle_id JOIN driver d ON d.id=t.driver_id;

-- Lịch sử CO₂; một POST_TRIP_ACCOUNTING CALCULATED hiện hành/chuyến.
SELECT trip_id, version_number, calculation_status, fuel_consumed_liters,
       ttw_co2_kg, accounting_boundary, factor_version
FROM emission_calculation ORDER BY trip_id, version_number;

SELECT trip_id, COUNT(*) FROM emission_calculation
WHERE calculation_type='POST_TRIP_ACCOUNTING' AND calculation_status='CALCULATED'
GROUP BY trip_id HAVING COUNT(*)>1;

-- Hội thoại và số tin; đọc thêm chat_message_read / chat_reaction khi cần.
SELECT c.id, c.title, c.version, COUNT(m.id) AS messages
FROM chat_conversation c LEFT JOIN chat_message m ON m.conversation_id=c.id
GROUP BY c.id,c.title,c.version;
```

## Các nhánh GitHub

| Nhánh / PR | Vai trò |
|---|---|
| `simplify/core-roles-keep-services` / #5 | Hướng triển khai hiện hành: microservices hiện có, bốn role, CO₂ TTW đơn giản, MySQL kể cả Chat, sửa luồng ghi dữ liệu |
| `fix/gateway-production-hardening` / #2 | Nền Gateway/platform; #5 kế thừa. Mốc kiểm thử Mongo trong #2 là bằng chứng lịch sử trước chuyển đổi SQL. |
| `fix/carbon-measurement-ledger` / #3 | Phương án ledger lớn trước yêu cầu thu gọn; V008 riêng, không merge cùng V008 đơn giản |
| `simplify/intern-logistics-mvp` / #4 | Phương án ba service đã bị thay thế; không dùng cho yêu cầu giữ các service chính |
| `codex/integrate-all-branches`, `develop`, `main`, feature/complete/initial | Mốc tích hợp hoặc lịch sử, không đồng nghĩa đã có các sửa ở #5 |

Sửa bằng commit mới có mục đích rõ, không đổi ngày/tác giả, không force-push hoặc xóa nhánh cũ. PR #5 vẫn là nơi review trước khi merge; chưa tự triển khai hay tự chuyển database ngoài môi trường kiểm thử.

## Bằng chứng và giới hạn

Xem `evidence/simple-carbon.json` và `evidence/mysql-chat-import.json`; các workflow xóa kết quả kế thừa và tạo mới mỗi lần chạy. Chat integration test cần schema riêng vì dọn bảng Chat sau mỗi ca. Kiểm thử SQL xác nhận các quy tắc đã nêu và tình huống lỗi/đồng thời cụ thể; không phải bằng chứng mọi luồng đều đúng tuyệt đối với mọi input hoặc hạ tầng. CO₂ là ước tính từ nhiên liệu khai báo, chưa đo kiểm đội xe ngoài thực địa.

### Chạy lại các kiểm tra

- `mvn -f backend/pom.xml verify`: toàn backend; cần CHAT_TEST_MYSQL_*, WAREHOUSE_TEST_* và MYSQL_TEST_* trên schema thử đã migrate, cùng GATEWAY_REDIS_TEST_PORT để bật đầy đủ các test tích hợp. Warehouse yêu cầu tên schema chứa `warehouse_fix_` nhằm tránh chạy nhầm.
- `python3 scripts/verify-chat-sql-import.py`: tạo schema thử mới, kiểm tra import/rollback/không ghi đè. Biến E2E_MYSQL_CONTAINER và E2E_MYSQL_ROOT_PASSWORD trỏ MySQL thử.
- `python3 scripts/verify-simple-carbon.py`: tự khởi động/dừng 7 JVM và schema thử; kiểm tra đặt đơn đồng thời, round-trip dữ liệu, điều phối và CO₂.
- Tùy chọn UI: sau khi `infra/gateway/real-stack.py start` và Vite 5173 trỏ Gateway 18888, chạy `python3 scripts/verify-booking-ui.py` trong môi trường có Playwright Python và Chromium. Bài thử làm mất phản hồi **sau commit**, reload và gửi lại cùng key; đọc DB xác nhận chỉ một đơn. Đầu ra mặc định `/tmp/verdant-booking-ui`. Dừng stack sau khi kiểm tra.

Các runner `real-stack`/import dùng tài khoản root **chỉ cho container MySQL thử được chọn**, không dùng cho dữ liệu nghiệp vụ hoặc môi trường triển khai.
