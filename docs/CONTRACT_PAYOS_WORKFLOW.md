# Hợp đồng doanh nghiệp và thanh toán PayOS

## Luồng áp dụng

Doanh nghiệp khách hàng đăng ký dịch vụ vận tải. Nhân sự hệ thống kiểm tra hồ sơ doanh nghiệp và liên hệ đã đăng ký trước khi phát hành hợp đồng.

```mermaid
flowchart TD
  A[Doanh nghiệp đăng ký dịch vụ] --> B[Đối chiếu đăng ký doanh nghiệp, MST và liên hệ]
  B --> C[Quản trị phát hành hợp đồng]
  C --> D[Lưu bản PDF, nội dung và SHA-256 bất biến]
  D --> E[Outbox bền vững]
  E --> F[Kafka contract mail]
  F --> G[Inbox chống trùng và email đính kèm PDF]
  G --> H[Nhà cung cấp email xác nhận gửi]
  H --> I[Khách hàng đăng nhập và nộp PDF đã ký cùng hồ sơ đại diện]
  I --> J[Chờ thẩm định]
  J --> K{Người duyệt độc lập đối chiếu hồ sơ}
  K -->|Cần bổ sung| I
  K -->|Đạt và có biên bản| L[Kích hoạt hợp đồng]
  L --> M[Kiểm tra hóa đơn, doanh nghiệp và cước hợp đồng]
  M --> N[Lưu mã đơn PayOS trước khi gọi mạng]
  N --> O[Trang thanh toán PayOS]
  O --> P[Webhook có chữ ký và truy vấn PayOS đối soát]
  P --> Q{Đúng mã đơn, link, tiền và trạng thái PAID}
  Q -->|Đúng| R[Khóa hóa đơn và ghi PAID một lần]
  R --> S[Hồ sơ thanh toán và outbox cùng giao dịch DB]
  S --> T[Kafka payment evidence]
  T --> U[Inbox email, chứng từ và thông báo kết quả]
```

## Xác minh người ký

Bản tải lên chuyển thành hồ sơ chờ thẩm định. Mã SHA-256 ghi nhận nội dung tài liệu. Chữ ký số cần được kiểm tra theo chứng thư, chuỗi tin cậy, trạng thái thu hồi, thời điểm ký và nội dung được ký. Nhân sự thẩm định cần đối chiếu mã số thuế, người đại diện pháp luật hoặc văn bản ủy quyền và xác nhận qua liên hệ doanh nghiệp đã được xác minh độc lập.

Phiên bản này lưu kết quả thẩm định thủ công cùng tham chiếu biên bản. Chưa tích hợp nhà cung cấp xác minh chứng thư hoặc định danh điện tử. Độ chính xác của quyết định phụ thuộc vào bằng chứng và công việc đối chiếu của người thẩm định. Cần lựa chọn nhà cung cấp trước khi triển khai xác minh tự động.

Người phát hành, người nộp và người duyệt được phân tách bằng tài khoản. Hai tài khoản quản trị độc lập cần đảm nhiệm phát hành và duyệt. Mọi lần nộp, duyệt, trả hồ sơ lưu lịch sử kèm tài liệu. Sửa điều khoản sau phát hành làm bước duyệt bị chặn. Khóa phiên bản JPA phát hiện cập nhật đồng thời.

Tài liệu PDF giới hạn 2 MB mỗi tệp, được kiểm tra cấu trúc, trạng thái mã hóa và một số hành động/tệp nhúng. Đây là kiểm tra tiếp nhận tài liệu. Dịch vụ kiểm tra mã độc và xác minh PAdES chuyên dụng cần được bổ sung khi chọn nhà cung cấp lưu trữ/chữ ký.

## Quyền và tính nhất quán

- Email mời lấy từ hồ sơ doanh nghiệp có KYC VERIFIED. Khách hàng không chọn lại người nhận qua form.
- Form chỉ nhận hồ sơ sau khi nhà cung cấp email trả SENT. SENT ghi nhận việc nhà cung cấp chấp nhận gửi. Việc thư vào Inbox cần webhook giao nhận của nhà cung cấp email.
- Quyền khách hàng được đối chiếu với customer_id hoặc company_id trong cơ sở dữ liệu.
- API hợp đồng và thanh toán lọc kết quả theo doanh nghiệp. Tài liệu đại diện chỉ được tải qua endpoint quản trị.
- Kích hoạt hợp đồng qua quy trình thẩm định. API ký bằng tên người dùng và autoSign cũ bị chặn.
- Hợp đồng cũ SIGNED_ACTIVE có thể được phát hành lại để thẩm định. PayOS và chọn hạn mức Net30 yêu cầu hồ sơ APPROVED.
- PayOS chỉ mở hóa đơn PENDING, doanh nghiệp còn được xác minh và cước khớp hợp đồng đã duyệt.
- Mã đơn PayOS được lưu trước khi gọi mạng, dùng lại khi thử lại sau timeout. Ràng buộc duy nhất giới hạn một ý định thanh toán cho mỗi vận đơn/doanh nghiệp.
- Đơn đã có phiên PayOS và thay đổi cước cần được đối soát trước khi tạo phiên mới. Hoàn tiền thực tế qua ngân hàng/PayOS cần quy trình riêng. Endpoint hoàn tiền cũ quản trị chỉ ghi nhận sổ cái.
- Redirect về frontend dùng để tiếp tục trải nghiệm. Trạng thái PAID đến từ webhook đã kiểm tra HMAC và truy vấn trạng thái PayOS.
- Khi khách hàng chuyển nhiều lần, số tiền mỗi callback là khoản chuyển riêng. Chỉ xác nhận khi tổng tiền PayOS báo đã nhận khớp hóa đơn và trạng thái PAID. Chuyển thừa hoặc thiếu cần đối soát.
- Callback gửi lặp chỉ lưu hồ sơ thành công một lần. Lỗi tạm thời trả lỗi để PayOS có thể gửi lại.
- Webhook mẫu đã ký khi đăng ký kênh được tiếp nhận và bỏ qua khi chưa có đơn tương ứng.
- Mọi email thành công tiếp tục dùng transactional outbox và inbox hiện có. Khi Kafka hoặc email tạm lỗi, dữ liệu còn trong hàng đợi. Trạng thái FAILED hoặc REVIEW_REQUIRED cần nhân sự đối soát.
- Kafka có thể phát lại sau lỗi. Inbox dùng khóa sự kiện duy nhất. Yêu cầu gửi email dùng idempotency key của nhà cung cấp. Cần giám sát các tình huống tiến trình dừng giữa lúc nhà cung cấp nhận yêu cầu và lúc DB commit.

## Cấu hình chạy thật

Áp dụng migration V061 qua Flyway cùng chuỗi migration hiện có. Dịch vụ payment và notification cần truy cập các bảng mới. Repository hiện dùng chung PostgreSQL.

Cấu hình qua secret manager và môi trường triển khai.

- CCADRO_PAYOS_CLIENT_ID
- CCADRO_PAYOS_API_KEY
- CCADRO_PAYOS_CHECKSUM_KEY
- CCADRO_PAYOS_RETURN_URL
- CCADRO_PAYOS_CANCEL_URL
- CCADRO_CONTRACT_PORTAL_URL, URL HTTPS của cổng khách hàng
- CCADRO_BREVO_API_KEY và cấu hình sender/domain đã được nhà cung cấp email chấp thuận
- CCADRO_EMAIL_MODE ở chế độ gửi thật
- CCADRO_PAYMENT_KAFKA_ENABLED=true và bootstrap servers
- CCADRO_CONTRACT_MAIL_TOPIC, mặc định ccadro.contract.mail.v1
- Các topic payment evidence và email status hiện có

Tạo topic hợp đồng với cấu hình replication và quyền producer/consumer phù hợp môi trường. Webhook PayOS công khai tại /api/v1/payments/webhook/payos qua HTTPS. Các endpoint nội bộ của payment/notification chỉ được truy cập từ mạng dịch vụ và gateway xác thực. Gateway phải loại header danh tính do client tự gửi, như cơ chế hiện có.

Cổng khách hàng có form trong chi tiết hợp đồng. Quản trị mở Quản lý dữ liệu, Hợp đồng doanh nghiệp để phát hành và duyệt. Quản trị có thể tải hợp đồng đã ký và hồ sơ đại diện trước khi nhập biên bản đối chiếu.

Cần pháp chế duyệt mẫu hợp đồng, thông tin pháp lý của đơn vị vận tải và quy tắc ủy quyền trước khi phát hành cho khách hàng thật. Cấu hình hồ sơ pháp lý demo của repository cần được thay bằng thông tin doanh nghiệp vận hành.

## Căn cứ tích hợp

Đối chiếu API PayOS tạo link, đọc trạng thái, cấu trúc webhook và HMAC-SHA256 theo tài liệu chính thức. https://payos.vn/docs/api/

## Phạm vi kiểm chứng

Kiểm thử backend cho webhook hợp lệ, sai chữ ký, sai tiền, webhook lặp, người tự duyệt, sửa điều khoản và duyệt thiếu bằng chứng. Kiểm thử frontend cho email chưa gửi, nộp hai PDF và hiển thị trạng thái chờ thẩm định. Kiểm tra migration trên PostgreSQL trong giao dịch rollback.

Chưa thực hiện giao dịch PayOS thật, gửi email thật, xác minh chứng thư nhà cung cấp hoặc đo tải Kafka trong hạ tầng triển khai. Các bước này cần tài khoản và cấu hình dịch vụ thực.
