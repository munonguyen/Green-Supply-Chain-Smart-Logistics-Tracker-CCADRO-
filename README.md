# Verdant — MVP microservices cho quản lý vận tải

Bản nhỏ cho một lập trình viên, **giữ microservices**: ba service Spring Boot, một frontend React và một MySQL với ba schema riêng. Phạm vi là vận tải hàng khô bằng xe tải diesel, một đơn cho mỗi chuyến.

**Tạo đơn → phân công xe/tài xế → bắt đầu → giao hàng → hoàn tất cả chu kỳ → khai nhiên liệu → duyệt → xem CO₂ TTW tham khảo.**

Nhánh thay thế: `simplify/intern-logistics-mvp`. Bản đầy đủ và các PR Gateway/carbon trước được giữ riêng. MVP dùng schema mới `verdant_identity`, `verdant_logistics`, `verdant_carbon`; không tự chuyển hay xóa dữ liệu của hệ thống cũ.

## Chạy bằng Docker

Cần Docker Desktop hoặc Docker Engine + Compose. Dùng Python 3 để tạo cấu hình cục bộ một lần:

```bash
python3 scripts/setup.py
docker compose up -d --build --wait
```

Nếu không dùng Python, sao chép `.env.example` thành `.env`, điền các mật khẩu và khóa `INTERNAL_JWT_SECRET` ít nhất 32 byte UTF-8. `APP_INITIAL_PASSWORD` cần ít nhất 12 ký tự, tối đa 72 byte UTF-8.

Mở **http://localhost:8088**. Khi `APP_DEMO_ENABLED=true` và DB trống:

| Đăng nhập | Vai trò |
|---|---|
| `operator` | Điều phối |
| `driver` | Tài xế demo |
| `customer` | Khách hàng demo |

Mật khẩu nằm ở `APP_INITIAL_PASSWORD` trong `.env`; không có mật khẩu cố định trong mã. Chỉ tạo tài khoản mẫu khi DB trống. Đổi `.env` không đổi mật khẩu đã lưu. Script tạo `.env` không ghi đè tệp đã tồn tại.

```bash
docker compose down  # Dừng các service, giữ dữ liệu MySQL
```

## Chạy để phát triển

Cần JDK 17, Maven 3.9+, Node **22.12+** (khuyến nghị Node 24), MySQL 8.4 và Python 3 cho script chạy cục bộ.

1. Chuẩn bị `.env`, chạy MySQL và build:

```bash
docker compose up -d mysql
mvn -B -f backend/pom.xml package
```

2. Mỗi terminal chạy một service. Script chỉ nạp mật khẩu DB tương ứng từ `.env`:

```bash
python3 scripts/run-service.py identity
python3 scripts/run-service.py logistics
python3 scripts/run-service.py carbon
```

3. Mở terminal frontend:

```bash
npm --prefix frontend ci
npm --prefix frontend run dev
```

Frontend: http://localhost:5173. Gateway: http://localhost:8088. Logistics dùng cổng 8091, Carbon 8092 khi chạy bằng script, mặc định loopback. Trong Docker chỉ Gateway xuất cổng HTTP ra máy chủ; hai service nghiệp vụ nằm trong mạng riêng.

Vite chuyển `/api` sang Gateway. Trình duyệt dùng HttpOnly cookie và CSRF của Spring Security. Gateway gửi JWT nội bộ ngắn hạn, có chữ ký, issuer và audience đúng service. Không tin danh tính client tự gửi bằng `X-Auth-*`. Các lời gọi nội bộ có timeout và không tự gửi lại thao tác ghi.

## Phạm vi còn lại

- **Khách:** tạo/xem đơn của mình; hủy khi còn mới; xem trạng thái và CO₂ tham khảo đã duyệt.
- **Điều phối:** quản lý xe/tài khoản; phân công thủ công; duyệt nhiên liệu; xuất CSV.
- **Tài xế:** chỉ thao tác chuyến được giao; ghi người nhận; kết thúc cả chặng có tải/rỗng; nộp nhiên liệu và bản điều chỉnh.
- Kiểm tra sức chở, xe/tài xế đang bận, quyền theo chủ đơn/chuyến và thứ tự trạng thái.

Để sau MVP: thanh toán, hợp đồng, kho/hub, chat, tuyển dụng, Pareto, GPS trực tiếp, IoT, xe điện, phân bổ nhiều đơn, quyền động, hash/replay và HA/DR. [Phạm vi cụ thể](docs/mvp/PHAM_VI_MVP.md).

## CO₂ được tính thế nào?

```text
Lít tiêu thụ = tồn đầu + nạp vào − tồn cuối − tháo/chuyển ra
CO₂ TTW tham khảo = lít tiêu thụ × hệ số diesel tham khảo
```

Hệ số: EPA 2025, 10,21 kg CO₂/US gallon; 1 US gallon = 3,785411784 lít. Nguồn và phiên bản được lưu cùng kết quả. Nhiên liệu toàn chu kỳ đã gồm chạy rỗng nên không cộng thêm kg/km.

**Đây là CO₂ TTW tham khảo, không phải CO₂e WTW, đo khí thải trực tiếp hoặc chứng nhận ISO/GLEC.** Chưa kiểm chứng hệ số cho từng lô nhiên liệu Việt Nam hay độ chính xác thực địa. Thiếu/chưa duyệt nhiên liệu là chưa có kết quả, không coi là 0. Bản sửa phải duyệt lại; lịch sử cũ không cộng vào báo cáo hiện hành.

## Cấu trúc

| Service | Trách nhiệm | Schema |
|---|---|---|
| `identity-gateway` | Đăng nhập, tài khoản, ba vai trò, proxy API và giao diện đóng gói | `verdant_identity` |
| `logistics-service` | Xe, đơn, phân công, trạng thái và quãng đường chuyến | `verdant_logistics` |
| `carbon-service` | Nhiên liệu, duyệt, CO₂ TTW tham khảo và báo cáo | `verdant_carbon` |
| `common` | Thư viện DTO HTTP, lỗi API và JWT; **không chạy riêng** | Không có |

Mỗi service có JAR, migration và tài khoản DB riêng. Không dùng entity JPA hoặc join xuyên schema. Bốn bảng nghiệp vụ: `app_account`, `vehicle`, `shipment`, `fuel_entry`; mỗi schema có bảng lịch sử Flyway riêng.

Frontend ở `frontend/src/pages`, biểu mẫu nhỏ ở `components`, HTTP ở `api.js`. Không cần Redis, MongoDB, Kafka hoặc Eureka. Địa chỉ service dùng biến môi trường và Docker DNS.

## Kiểm tra

```bash
mvn -B -f backend/pom.xml verify
npm --prefix frontend run lint
npm --prefix frontend test
npm --prefix frontend run build
```

Để chạy ba JVM và kiểm tra HTTP/MySQL thật trên **MySQL thử cục bộ**:

```bash
python3 -m venv .venv
.venv/bin/pip install -r scripts/test-requirements.txt
MVP_TEST_MYSQL_PASSWORD='mật-khẩu-root-mysql-thử' \
  .venv/bin/python scripts/test_stack.py
```

Runner chỉ nhận MySQL loopback, tạo ba schema/tài khoản thử tên ngẫu nhiên rồi dừng đúng các JVM và xóa đúng dữ liệu thử nó tạo. Không dùng schema vận hành. Runner kiểm tra quyền DB riêng, Carbon tắt thì Logistics vẫn phục vụ, và khởi động lại Carbon còn dữ liệu. CI chạy bộ này và build/khởi động Docker cả ba service.

`scripts/smoke.py` thử ứng dụng Docker qua Gateway, tạo dữ liệu Synthetic; chỉ dùng ở demo. Đây không phải kiểm chứng độ chính xác thực địa.

- [Thiết kế và API](docs/mvp/THIET_KE.md)
- [Kịch bản demo và tự giải thích](docs/mvp/DEMO.md)
- [BRD đầy đủ ban đầu — phạm vi rộng hơn MVP](docs/reference/ORIGINAL_BRD.docx)

Bản phục vụ học tập/demo, chưa nghiệm thu vận hành thực tế. Khi dùng HTTPS cần bật `SESSION_COOKIE_SECURE=true`; tắt dữ liệu demo và chuẩn bị quy trình tài khoản/backup phù hợp.
