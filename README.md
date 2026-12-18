# Verdant — quản lý chuyến xe và ước tính CO₂

**Trước khi gắn domain:** xem [trạng thái các sửa chặn public và điều kiện nghiệm thu](docs/deployment/PUBLIC_RELEASE_STATUS_VI.md).

MVP học tập/thực tập dùng **microservices**, React/Vite, Java 17/Spring Boot 4 và MySQL 8.4. Giữ 11 service nghiệp vụ, API Gateway và Eureka; năm vai trò trung tâm: **ADMIN, OPERATOR, REVIEWER, DRIVER, CUSTOMER**.

**Luồng chính đã được kiểm thử:** tạo vận đơn → chọn tuyến → phân công xe/tài xế → checklist/xuất phát → giao hàng → kết thúc cả chu kỳ → khai nhiên liệu diesel → ước tính CO₂ TTW → báo cáo tháng. Đây chưa phải hệ thống hoàn chỉnh toàn bộ BRD hoặc vận hành production.

- [Bộ hình flow toàn bộ nghiệp vụ: PNG, SVG và HTML phóng to](docs/flows/README.md)
- [Controller mỏng theo BookShop và kiểm tra kiến trúc](docs/refactoring/THIN_CONTROLLERS_VI.md)
- [Clean toàn bộ service: filter, annotation và controller/service](docs/refactoring/ALL_SERVICES_ANNOTATIONS_VI.md)
- [Clean Identity theo cấu trúc và annotation của BookShop](docs/refactoring/IDENTITY_ANNOTATIONS_VI.md)
- [Đánh giá hệ thống ở mốc trước, giữ để đối chiếu lịch sử](docs/readiness/SYSTEM_REVIEW_VI.md)
- [Lộ trình tham chiếu tháng 6–12/2026](docs/readiness/ROADMAP_JUNE_DECEMBER_2026_VI.md)
- [Nhánh, commit và thứ tự review](docs/readiness/BRANCHES_AND_COMMITS_VI.md)
- [MySQL, migration và cách đọc bảng](docs/simplification/MYSQL_ONLY_VI.md)
- [Audit tìm kiếm MySQL, query và tải đồng thời](docs/performance/QUERY_CONCURRENCY_REVIEW_VI.md)
- [Các sửa query, phân trang hub và kết quả đo lại](docs/performance/QUERY_HARDENING_RESULTS_VI.md)

## Chọn đúng nhánh

Nhánh đang bàn giao là `refactor/all-services-annotation-security`, kế thừa `refactor/identity-annotation-security` ([PR #17](https://github.com/munonguyen/Green-Supply-Chain-Smart-Logistics-Tracker-CCADRO-/pull/17)). Nhánh này có năm role, cookie-only refresh, các sửa payment/public và refactor phân quyền/controller/service trên toàn bộ service nghiệp vụ. Các PR vẫn cần review; đây chưa phải bản đã merge/release trên `main`. Dùng đúng nhánh để tránh chạy lại bản cũ thiếu các sửa mới:

```bash
git clone --branch refactor/all-services-annotation-security https://github.com/munonguyen/Green-Supply-Chain-Smart-Logistics-Tracker-CCADRO-.git
cd Green-Supply-Chain-Smart-Logistics-Tracker-CCADRO-
```

Không ghép V008 ledger của PR #3 với V008 đơn giản của PR #5. Một phần lịch sử cũ đã được tái lập ngày trước đợt này; [bảng đối chiếu và giới hạn](docs/development/history-rewrite/README.md) được giữ nguyên. Lộ trình từ tháng 6 là kế hoạch tham chiếu, không phải chứng cứ đã làm việc vào tháng đó.

## Cài mới

Linux/WSL2, Bash 4+, Java 17, Maven 3.9+, Node 22 LTS/npm, Python 3 có venv, Docker Engine/Compose v2 và curl. Windows dùng WSL2; chưa xác minh chạy native Windows/macOS. Cần đủ RAM cho 13 JVM và ba container; cần chừa dung lượng cho image/build. Startup báo lỗi khi cổng bận, không chiếm hoặc giết process khác.

```bash
make setup
```

Lệnh tạo `.env` và secret ngẫu nhiên nếu chưa có, chờ MySQL/Redis/Kafka, chạy Flyway V001–V017, cài Python tools vào `.venv`, đóng gói JAR và build frontend. Không tự seed dữ liệu giả, tạo mật khẩu mặc định hoặc bật sandbox thanh toán thành giao dịch thật.

Tạo Admin đầu tiên trên DB **chưa có user**. Nạp `.env` rồi nhập mật khẩu khi được hỏi:

```bash
set -a; source .env; set +a
.venv/bin/python scripts/database/bootstrap-admin.py --email your-email@example.com
make start
```

Sau đó đăng nhập, tạo tài khoản qua Admin và cấp đúng vai trò. Khách cần liên kết doanh nghiệp; tài xế cần hồ sơ đủ điều kiện trước phân công. Role REVIEWER xử lý ứng tuyển và đánh giá chất lượng tại `/review`; xem [quy trình kiểm duyệt](docs/simplification/REVIEWER_WORKFLOW_VI.md) và [giao diện console dùng chung](docs/design/REVIEWER_CONSOLE_STYLE_VI.md). Xem [quyền và chuyển tài khoản cũ](docs/simplification/CORE_ROLES_VI.md).

## Các địa chỉ mặc định

| Thành phần | Cổng | Mục đích |
|---|---:|---|
| React/Vite | 5173 | Giao diện người dùng |
| API Gateway | 8888 | API chung `/api/v1/**` |
| Identity | 8080 | Tài khoản/doanh nghiệp |
| Asset | 8081 | Xe, tài xế, container, kiểm tra/kho |
| Shipment | 8082 | Vận đơn và phân công |
| Routing | 8083 | Phương án/chốt tuyến |
| Tracking | 8084 | Chuyến, GPS, trạng thái |
| Carbon | 8085 | ePOD, ước tính CO₂, báo cáo |
| Incident | 8086 | Sự cố/điểm vi phạm |
| Notification | 8087 | Thông báo/email/outbox |
| Payment | 8088 | Thanh toán/hợp đồng |
| Hub/Shipper | 8089 | Bưu cục/chặng cuối |
| Chat | 8090 / 8091 | REST / Socket.IO |
| Eureka | 8761 | Registry kỹ thuật |
| Gateway management | 9888 | `/livez`, `/readyz`, không phải API công khai |

Cloud/shared máy có thể dành riêng các cổng trên: đổi `*_PORT` và URL liên quan trong cấu hình trước khi chạy. CI dùng cổng 18xxx và frontend 15173 để tránh xung đột. Khi đổi cấu hình, dừng process thuộc project rồi khởi động lại. Có thể dùng `CCADRO_ENV_FILE=.env.my-test.test`; tên container, network và volume có biến override trong `.env.example`. Mặc định giữ tên volume cũ để không che dữ liệu đã có.

## Kiểm tra và dừng

```bash
make test-tools       # PID ownership, smoke/simulator không báo thành công giả
make test             # Backend + frontend; test tích hợp SQL cần bật biến riêng
make smoke           # Read-only startup smoke; cần SMOKE_TOKEN của phiên đăng nhập hiện hành
make stop            # Chỉ dừng process có record thuộc đúng project
```

`SMOKE_TOKEN` được nạp vào environment riêng trước `make smoke`, không commit token. Thiếu token/backend/DB/frontend sẽ trả lỗi; smoke không tự tạo đơn, tính tuyến hoặc gửi GPS. [Runner nghiệp vụ và SQL](docs/simplification/MYSQL_ONLY_VI.md) kiểm tra luồng đầy đủ trên dữ liệu thử riêng. `make verify-setup` là kiểm tra cài mới có tạo container/schema/Admin **tổng hợp** tên riêng; chỉ chạy trên máy thử với các cổng yêu cầu đang trống.

Dùng `scripts/dev-stop.sh --all` để dừng cả Compose của cấu hình đang chọn. Lệnh này không xóa volume. `make reset-db` là thao tác phá dữ liệu, yêu cầu `CCADRO_ALLOW_DATABASE_RESET=true` rõ ràng; không dùng cho dữ liệu cần giữ.

## GPS và CO₂

```bash
scripts/simulate-trip.sh normal --dry-run
```

Gửi thật vào DB thử cần `SIM_TRIP_ID`, `SIM_VEHICLE_ID`, `SIM_TOKEN` của tài xế/chuyến được giao, và `BACKEND_URL` khi đổi Gateway. Server từ chối/không kết nối được làm simulator trả lỗi. Dry run không gửi dữ liệu, không chứng minh phát hiện lệch tuyến hay giao thông thật.

CO₂ sau chuyến diesel = lít đã tiêu thụ khai báo toàn chu kỳ × hệ số EPA có nguồn/phiên bản. Gồm chạy rỗng/chờ nếu dùng cùng lượng nhiên liệu; không cộng lần hai. Kết quả là **ước tính CO₂ TTW**, chưa phải CO₂e WTW, chứng nhận ISO/GLEC hoặc phép đo chính xác đã đối chứng ngoài thực địa.

## Cấu trúc

`backend/*-service`: các app nghiệp vụ độc lập; `api-gateway` và `eureka-server` là app hạ tầng. `database-core`, `energy-core`, `pagination-core`, `observability-core` là thư viện. `backend/db/mysql` là migration hiện hành; PostgreSQL cũ được lưu lịch sử. MySQL lưu nghiệp vụ/GPS/Chat, Redis dùng cache/quota/revocation, Kafka chuyển sự kiện. Hiện dùng một schema MySQL chung, không tuyên bố database-per-service.

Frontend đặt portal ở `frontend/src/systems/{admin,operations,driver,customer,hub}`; hub và các tài khoản cũ giữ các đường tương thích riêng. Không dùng mô tả monolith, tài khoản `admin/123` hoặc checklist “mọi UC đã hoàn tất” trong tài liệu cũ để nghiệm thu bản hiện hành.

Các thay đổi relay, Kafka bền vững trên môi trường dev và design system: [hướng dẫn triển khai và bằng chứng](docs/performance/KAFKA_DESIGN_FIXES_VI.md).

Các chốt quyền tài xế, Net-30, bảo dưỡng, GPS và phục hồi điều phối: [hướng dẫn nghiệp vụ và migration V015](docs/business-workflow-guards/README_VI.md).

Kiến trúc và kế hoạch mở rộng hiện hành: [MySQL, Redis quota, sharding/replication](docs/ARCHITECTURE_CURRENT_VI.md). Không dùng các đề xuất PostgreSQL cũ làm cấu hình triển khai hiện tại.
