# Vận hành đăng ký doanh nghiệp, hợp đồng và thanh toán

## Hai quy trình riêng

```mermaid
flowchart TD
  A[Tài khoản khách hàng] --> B[Form đăng ký doanh nghiệp và hồ sơ thẩm quyền]
  B --> C[Quản trị viên thẩm định doanh nghiệp]
  C -->|Cần bổ sung| B
  C -->|Duyệt| D[Liên kết tài khoản với doanh nghiệp]
  D --> E[Email hợp đồng hợp tác MASTER_MSA]
  E --> F[Khách hàng gửi lại PDF có chữ ký]
  F --> G[Người độc lập kiểm tra nội dung, người ký và bằng chứng]
  G -->|Từ chối| F
  G -->|Duyệt và trong thời hạn hiệu lực| H[Đủ điều kiện hợp tác]
  H --> I[Email hợp đồng từng chuyến SPOT_TRIP]
  I --> J[Gửi lại PDF có chữ ký trên hồ sơ doanh nghiệp đã duyệt]
  J --> K[Thẩm định độc lập hợp đồng chuyến]
  K -->|Yêu cầu gửi lại| J
  K -->|Duyệt| L[Phát hành khoản phải thu và lệnh PayOS]
  L --> M[Webhook có HMAC hợp lệ và truy vấn lại tổng tiền từ PayOS]
  M -->|Chưa đủ tiền hoặc lệch dữ liệu| N[Giữ trạng thái chờ, cần đối soát]
  M -->|Đúng lệnh, đúng tổng tiền và đủ điều kiện| O[PAID và lưu chứng từ bất biến]
  O --> P[Kafka chuyển công việc email biên nhận]
  P --> Q[Nhà cung cấp xác nhận tiếp nhận]
  P -->|Kết quả gửi chưa rõ| R[Đối soát nhà cung cấp trước khi gửi lại]
```

Hồ sơ đăng ký doanh nghiệp chỉ nộp ở giai đoạn đăng ký ban đầu. Mỗi hợp đồng gửi lại chỉ cần bản PDF có chữ ký và người đại diện đã được duyệt. Email tiếp nhận hồ sơ không kích hoạt hợp tác. Email tiếp nhận bản ký không đồng nghĩa đã duyệt hợp đồng.

## Những kiểm soát đang thực hiện

- Tài khoản phát hành và tài khoản nộp không được tự duyệt cùng hợp đồng. Việc phân công và xác minh người thẩm định thực tế thuộc quy trình quản trị doanh nghiệp. Quyết định duyệt phải có các bước kiểm tra và tham chiếu bằng chứng độc lập.
- Bản gửi lại phải dùng đúng hash của bản phát hành và đúng người đại diện đã duyệt. Thay đổi điều khoản sau phát hành chặn việc phê duyệt.
- `TEXT_MATCH` chỉ là hỗ trợ đối chiếu văn bản. `digital_signature_present` chỉ nhận biết cấu trúc chữ ký trong PDF. Cả hai đều không chứng minh chữ ký hợp lệ.
- Phương thức duyệt hiện tại được lưu rõ `MANUAL_INDEPENDENT_REVIEW`. Chưa có xác thực tự động chuỗi chứng thư, OCSP/CRL hoặc dấu thời gian. Không dùng kiểm thử bằng PDF fixture để chứng minh khả năng chống giả mạo chữ ký ngoài thực tế.
- Khóa dòng hóa đơn bao phủ kiểm tra và giữ mã lệnh PayOS trong cùng giao dịch. Quyết toán lấy mã hóa đơn trước, sau đó đọc hóa đơn dưới cùng loại khóa, tránh dùng trạng thái đã đọc trước khi chờ khóa.
- Phiên checkout phải khớp chính xác mã lệnh và tổng tiền. Callback từng khoản có thể là một phần tổng tiền, nhưng chỉ ghi nhận PAID khi truy vấn PayOS xác nhận đủ toàn bộ số tiền.
- Quyết toán không được thay đổi tổng hóa đơn đã giữ lệnh PayOS. Trường hợp có giảm trừ cần đối soát và xử lý điều chỉnh riêng. Giao dịch ghi sổ hoàn tiền nội bộ chưa chứng minh tiền đã được ngân hàng hoàn về.
- Webhook phát lại không tạo chứng từ lần hai. Chứng từ lưu nguyên PDF hợp đồng đã được duyệt.
- Kafka lỗi giữ sự kiện bền vững để thử lại. Email nghiệp vụ có kết quả chưa rõ hoặc bị gián đoạn sau khi giữ công việc chuyển `REVIEW_REQUIRED`, tránh tự động gửi lại khi nhà cung cấp có thể đã nhận.

## Màn hình giám sát

Vào `/admin/data`, mở **Giám sát quy trình doanh nghiệp và thanh toán**. API tương ứng `GET /api/v1/notifications/workflow-monitor` chỉ dành cho `ROLE_ADMIN`. Khách hàng và các tên role gần giống ADMIN bị từ chối. Gateway lấy danh tính từ token, không sử dụng header danh tính do khách hàng tự gửi.

Màn hình lấy snapshot PostgreSQL nhất quán và tự làm mới mỗi 30 giây khi mở. Đây là giám sát định kỳ, không phải luồng push tức thời. Khi tải lỗi, dữ liệu cũ được ghi rõ để tránh hiểu là dữ liệu hiện tại.

Các mục được kiểm tra gồm hồ sơ chờ/bị trả lại, hợp đồng chưa được thẩm định, tính độc lập và bằng chứng duyệt, hợp tác hết hạn, lệch tiền hóa đơn với lệnh PayOS, PAID thiếu chứng từ, sự kiện chưa đến inbox và email cần đối soát. Tổng số tính trên toàn bộ dữ liệu. Danh sách chi tiết giới hạn 100 mục, ưu tiên nghiêm trọng trước, bộ lọc áp dụng trên danh sách đó.

| Biến cấu hình | Mặc định | Ý nghĩa |
|---|---|---|
| `CCADRO_WORKFLOW_REVIEW_ALERT_HOURS` | 24 | Cảnh báo hồ sơ chờ thẩm định quá lâu |
| `CCADRO_WORKFLOW_DELIVERY_ALERT_SECONDS` | 300 | Cảnh báo chuyển sự kiện/email chậm |

Đây là ngưỡng cảnh báo vận hành, không thay đổi quyền phê duyệt hoặc điều kiện thanh toán. Ngưỡng 2 giây chỉ được dùng trong QA để kiểm tra cảnh báo nhanh.

## Xử lý cảnh báo

| Cảnh báo | Xử lý |
|---|---|
| Hồ sơ quá hạn | Phân công người thẩm định, đối chiếu nguồn đăng ký doanh nghiệp và liên hệ theo hồ sơ |
| Hợp đồng chưa được duyệt | Phát hành, nhận bản ký và thẩm định đúng thứ tự. Hợp đồng từ dữ liệu cũ không tự được coi là đã xác minh |
| Phê duyệt thiếu bằng chứng hoặc không độc lập | Ngừng sử dụng kết quả để xác nhận nghiệp vụ, kiểm tra lịch sử và thẩm định lại có kiểm soát |
| Kafka chậm/lỗi | Kiểm tra broker, topic, consumer và outbox. Không xóa sự kiện để làm sạch cảnh báo |
| Email REVIEW_REQUIRED | Tra cứu nhà cung cấp bằng ID/idempotency key, lưu tham chiếu đối soát trước khi gửi lại nếu thực sự cần |
| Tiền lệch | Đối chiếu ngân hàng, lệnh PayOS và hóa đơn. Không sửa tổng tiền để ép webhook thành công |
| PAID thiếu chứng từ | Xác minh giao dịch và bằng chứng gốc trước khi khôi phục dữ liệu. Không phát sinh chứng từ giả hoặc gửi email xác nhận chỉ dựa trên trạng thái cũ |

## Điều kiện nghiệm thu môi trường thật

Cấu hình đủ chưa đồng nghĩa nhà cung cấp đã kết nối thành công. Cần tài khoản PayOS, email gửi và tên miền được xác nhận, URL HTTPS thật, quy trình pháp chế/người thẩm định có thẩm quyền, và nhà cung cấp xác thực chữ ký nếu yêu cầu xác minh tự động. Khóa bí mật đặt trong Secrets.

Phải nghiệm thu bằng doanh nghiệp và người ký có thể đối chiếu độc lập, hợp đồng thực, giao dịch PayOS giá trị nhỏ được phép thực hiện, kiểm tra giao nhận email từ nhà cung cấp và xác nhận phía người nhận. `PROVIDER_ACCEPTED` chưa phải `DELIVERED`.

Tại lần kiểm tra 08/12/2026, môi trường chính chưa có Secrets PayOS/Brevo. QA dùng PostgreSQL riêng, Kafka thật và HTTP fixture cho nhà cung cấp. Kết quả QA xác nhận điều kiện chuyển trạng thái và xử lý lỗi trong phạm vi đó, chưa chứng minh thu tiền thật, email vào hộp thư hoặc tính pháp lý của chữ ký.

Dữ liệu cũ trên môi trường chính có giao dịch `PAY-2026-819201` mang trạng thái PAID nhưng thiếu chứng từ, cùng 4 hợp đồng chưa qua luồng thẩm định. Các bản ghi này được giữ để đối soát, không tự sửa thành hợp lệ.
