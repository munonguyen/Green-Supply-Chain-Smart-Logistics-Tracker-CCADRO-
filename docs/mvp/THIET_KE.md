# Microservices nhỏ, luồng nghiệp vụ ngắn

## Ba service

```mermaid
flowchart LR
  UI[React] --> G[Auth / Gateway]
  G --> L[Logistics]
  G --> C[Carbon]
  L -->|tra tài xế qua HTTP| G
  C -->|đọc chuyến hoàn tất qua HTTP| L
  G --> A[(Identity schema)]
  L --> B[(Logistics schema)]
  C --> D[(Carbon schema)]
```

Ba schema cùng chạy trên một MySQL để demo dễ khởi động. Mỗi service có tài khoản chỉ được truy cập schema của mình. Không có khóa ngoại hoặc join xuyên service; `common` chứa DTO HTTP và bảo mật, không chứa entity JPA.

| Dữ liệu | Nơi sở hữu |
|---|---|
| Tài khoản, mật khẩu BCrypt, vai trò | Auth/Gateway |
| Xe, đơn và trạng thái chuyến | Logistics |
| Nhiên liệu, bản điều chỉnh, người duyệt và hệ số đã dùng | Carbon |

Logistics giữ ID/tên khách, tài xế; kiểm tra tài khoản tài xế qua HTTP trước khi phân công. Carbon đọc thông tin chuyến đã hoàn tất và lưu phần thông tin cần cho báo cáo cùng bản khai. Thông tin đó là bản lưu tại thời điểm nộp, không phải entity dùng chung.

## Đăng nhập và giao tiếp

Trình duyệt đăng nhập tại Gateway bằng phiên HttpOnly cookie. POST/PUT phải có CSRF token. Gateway xác định người gọi từ phiên và tài khoản, rồi cấp JWT nội bộ ngắn hạn với role, issuer và audience đúng service. Không chuyển cookie hoặc tin danh tính client gửi qua `X-Auth-*`.

Logistics và Carbon chỉ nhận Bearer JWT hợp lệ, không nhận phiên trình duyệt. Endpoint `/internal/**` đòi scope nội bộ; token người dùng không có scope này. Khóa HMAC dùng chung là lựa chọn nhỏ cho demo, sinh trong `.env`, không gửi cho frontend. Đây chưa phải hệ thống IAM/SSO hoặc quản lý khóa cho production.

Địa chỉ service là cấu hình cố định/Docker DNS. HTTP có connect/read timeout; không tự retry thao tác ghi. Gateway giới hạn body proxy ở 64 KiB. Khi service nghiệp vụ không sẵn sàng, trả 503; không chế ra dữ liệu thay thế. Tắt Carbon sau khi khởi động không tắt Logistics.

## Trạng thái chuyến

```text
NEW → ASSIGNED → IN_TRANSIT → DELIVERED → COMPLETED
  ↘ CANCELLED
```

- Khách tạo đơn `NEW`; chỉ thấy đơn của mình.
- Điều phối chọn xe đủ sức chở và tài xế còn trống.
- Tài xế được giao mới được bắt đầu, ghi người nhận và kết thúc chu kỳ.
- `DELIVERED` còn giữ xe/tài xế cho đoạn rỗng/quay về. `COMPLETED` mới giải phóng nguồn lực.
- Khách hủy được `NEW`; điều phối hủy được `NEW`/`ASSIGNED`. Không hủy chuyến đã chạy trong MVP.
- Hoàn tất chuyến không bắt buộc có nhiên liệu ngay. Thiếu nhiên liệu là thiếu kết quả CO₂, không phải khóa xe vô thời hạn.

Controller kiểm tra role bằng `@PreAuthorize`; service kiểm tra chủ đơn/chuyến và trạng thái. Phân công khóa dòng đơn/xe trong transaction. Hai khóa duy nhất có điều kiện trên xe/tài xế đang mở ngăn gán trùng, kể cả khi hai yêu cầu đến đồng thời. CRUD xe nhỏ nằm trong controller; luồng nhiều bước có service riêng.

## Nhiên liệu và CO₂

Carbon có một bảng `fuel_entry`. Mỗi bản gắn với ID đơn, số `revision`, người nộp, các lượng nhiên liệu và căn cứ. Bản mới nhất quyết định kết quả hiện hành:

- `SUBMITTED`: chờ đối chiếu, chưa có CO₂ được duyệt.
- `APPROVED`: dùng lượng nhiên liệu và hệ số đã lưu để báo cáo.
- `REJECTED`: không có kết quả hiện hành; tài xế nộp bản khác.

Nộp bản điều chỉnh làm số cũ tạm rời báo cáo cho đến khi bản mới được duyệt. Lịch sử vẫn còn, không cộng nhiều bản cho một đơn. Không có API sửa trực tiếp bản đã duyệt. Tài xế không được duyệt; người duyệt phải khác người nộp. Khóa dòng và khóa duy nhất `(shipment_id, revision)` giữ quy tắc khi yêu cầu đồng thời.

`FuelMath` chỉ có hai phép tính:

```text
consumed = opening + refilled − closing − removed
co2 = consumed × (10.21 / 3.785411784)
```

Hệ số diesel tham khảo từ [EPA 2025, Table 2](https://www.epa.gov/system/files/documents/2025-01/ghg-emission-factors-hub-2025.pdf); làm tròn kết quả đến 3 chữ số thập phân kg HALF_UP. Hệ số, nguồn và phiên bản được lưu khi duyệt. Nhãn kết quả là `TTW_CO2_REFERENCE`.

Toàn bộ nhiên liệu đã gồm chạy rỗng nên không cộng thêm kg/km. Không suy CO₂e từ CO₂, chưa tính WTT, chưa kiểm chứng hệ số cho từng lô nhiên liệu Việt Nam. Không tuyên bố đo khí thải, chứng nhận ISO/GLEC hoặc độ chính xác ngoài thực địa. Dữ liệu hiện là khai báo có căn cứ, được người khác đối chiếu; không có xác thực thiết bị hay bảo đảm bất biến trước DBA.

## API trình duyệt qua Gateway

| API dưới `/api` | Quyền |
|---|---|
| `POST /auth/login`, `POST /auth/logout`, `GET /auth/me`, `GET /auth/csrf` | Đăng nhập/phiên/CSRF |
| `GET/POST /accounts` | Điều phối; ba role cố định |
| `GET/POST /vehicles`, `PUT /vehicles/{id}` | Điều phối; chỉ sửa xe không có chuyến mở |
| `GET /shipments`, `GET /shipments/{id}` | Lọc/kiểm tra theo chủ đơn hoặc tài xế |
| `POST /shipments` | Khách tạo đơn của mình |
| `POST /shipments/{id}/assign` | Điều phối |
| `POST /shipments/{id}/start`, `/deliver`, `/complete` | Tài xế được giao |
| `POST /shipments/{id}/cancel` | Khách sở hữu/điều phối, theo trạng thái |
| `GET /shipments/{id}/carbon` | Chủ đơn/tài xế/điều phối; kết quả tóm tắt |
| `GET/POST /shipments/{id}/fuel` | Xem: điều phối/tài xế được giao; nộp: tài xế |
| `POST /fuel/{id}/review` | Điều phối; chỉ bản mới nhất đang chờ |
| `GET /reports/co2` | Điều phối; bản mới nhất đã duyệt |

Khách không xem tồn bồn. API không trả password hash, không có endpoint tự nhận role, xóa lịch sử nhiên liệu hoặc sửa đơn đã hoàn tất.
