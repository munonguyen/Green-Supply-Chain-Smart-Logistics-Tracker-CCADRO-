# Đăng ký doanh nghiệp, hợp đồng hợp tác và hợp đồng từng chuyến

## Giai đoạn đăng ký hợp tác chính thức

Form hồ sơ thuộc bước đăng ký doanh nghiệp. Khách hàng cung cấp tên pháp lý, mã số thuế, thông tin đăng ký kinh doanh, liên hệ doanh nghiệp, người đại diện và tài liệu chứng minh thẩm quyền.

```mermaid
flowchart TD
 A[Khách hàng tạo tài khoản] --> B[Form đăng ký doanh nghiệp]
 B --> C[Nộp đăng ký kinh doanh và hồ sơ đại diện]
 C --> D{Quản trị xác minh độc lập}
 D -->|Cần bổ sung| B
 D -->|Đạt| E[Liên kết tài khoản với doanh nghiệp đã xác minh]
 E --> F[Phát hành hợp đồng hợp tác chính thức MASTER_MSA]
 F --> G[Doanh nghiệp ký và gửi lại hợp đồng hợp tác]
 G --> H[Đối chiếu nội dung và kiểm tra chữ ký]
 H --> I[Hợp đồng hợp tác có hiệu lực]
```

Duyệt hồ sơ doanh nghiệp tạo liên kết tài khoản và hồ sơ KYC. Hợp tác chính thức bắt đầu khi hợp đồng MASTER_MSA được xác nhận và còn hiệu lực. Việc duyệt đăng ký và xác nhận chữ ký hợp đồng có trạng thái riêng.

Khách hàng đã liên kết doanh nghiệp sử dụng hồ sơ hiện có. Khi người đại diện hoặc thẩm quyền thay đổi, cần cập nhật và xác minh lại hồ sơ doanh nghiệp trước khi xác nhận hợp đồng mới.

## Giai đoạn làm việc từng chuyến

```mermaid
flowchart TD
 A[Doanh nghiệp có hợp đồng hợp tác còn hiệu lực] --> B[Thỏa thuận chuyến và phát hành hợp đồng SPOT_TRIP]
 B --> C[Email hợp đồng từng chuyến]
 C --> D[Khách hàng ký và gửi lại bản hợp đồng có chữ ký]
 D --> E[Đối chiếu phiên bản, nội dung và người ký đã được duyệt]
 E --> F{Người kiểm tra xác nhận bản gửi lại}
 F -->|Cần ký hoặc gửi lại| D
 F -->|Hợp lệ| G[Mở thanh toán PayOS]
 G --> H[Webhook có chữ ký và đối soát số tiền qua API PayOS]
 H --> I[Ghi nhận PAID một lần và lưu chứng từ]
 I --> J[Kafka chuyển email xác nhận thanh toán]
```

Mỗi lần vận tải khách hàng gửi lại bản PDF có chữ ký. Hồ sơ đăng ký kinh doanh và giấy tờ đại diện được lưu tại đăng ký doanh nghiệp. Người kiểm tra đối chiếu người ký với người đại diện đang được duyệt.

## Kiểm tra hợp đồng gửi lại

- Lưu riêng bản phát hành, bản gửi lại, mã SHA-256 và phiên bản phát hành mà khách hàng xác nhận đang ký.
- Chứng từ và email thanh toán sử dụng đúng tệp hợp đồng đã được xác nhận, giữ nguyên dữ liệu chữ ký trong tệp.
- Đối chiếu văn bản PDF và số trang. TEXT_MATCH là tín hiệu văn bản khớp.
- Bản scan, tệp thiếu lớp văn bản hoặc nội dung không trùng chuyển MANUAL_COMPARISON_REQUIRED để kiểm tra trực quan.
- Ghi nhận tệp có trường chữ ký số hay không. Trạng thái này cần được đọc cùng kết quả kiểm tra chứng thư.
- Người xác nhận cần đối chiếu nội dung, người ký với hồ sơ đại diện đã duyệt, chữ ký và lưu biên bản kiểm tra.
- Người phát hành và người gửi không được tự xác nhận.
- Sửa điều khoản sau phát hành làm bước xác nhận bị chặn.
- Hợp đồng hợp tác phải còn hiệu lực trước khi phát hành, nhận hoặc xác nhận hợp đồng chuyến và trước khi mở thanh toán.
- Hồ sơ chữ ký và các lần gửi lại được lưu lịch sử. Tiếp nhận tài liệu giữ trạng thái PENDING_REVIEW cho tới khi có quyết định.

SHA-256 phục vụ kiểm tra tính toàn vẹn. Đối chiếu văn bản và phát hiện trường chữ ký hỗ trợ người kiểm tra. Xác thực chữ ký số cần kiểm tra mật mã, chứng thư, chuỗi tin cậy, thu hồi, thời điểm ký và thẩm quyền. Phiên bản này vẫn sử dụng xác minh độc lập có lưu bằng chứng. Chưa tích hợp nhà cung cấp xác minh chứng thư hoặc nhận dạng chữ ký viết tay tự động.

## Giao diện và API

Khách hàng dùng form Đăng ký doanh nghiệp hợp tác trong cổng khách hàng. Quản trị dùng Thẩm định đăng ký doanh nghiệp tại Quản lý dữ liệu. Sau khi được duyệt, khách hàng cập nhật phiên doanh nghiệp để nhận thông tin liên kết mới.

Các hợp đồng MASTER_MSA và SPOT_TRIP có tên riêng trong phần xác nhận hợp đồng. Phần gửi lại hợp đồng nhận một PDF có chữ ký và sử dụng người đại diện đã được duyệt từ hồ sơ doanh nghiệp.

API đăng ký thuộc identity-service.

- GET và POST /api/v1/companies/onboarding/me
- GET /api/v1/companies/onboarding
- POST /api/v1/companies/onboarding/{id}/review
- GET /api/v1/companies/onboarding/{id}/attachment

API phát hành và xác nhận hợp đồng thuộc payment-service.

- POST /api/v1/contracts/{number}/verification/invite
- GET /api/v1/contracts/{number}/verification/document
- POST /api/v1/contracts/{number}/verification/submission
- POST /api/v1/contracts/{number}/verification/review

Các trường authorityReference và authorityPdfBase64 cũ được giữ tương thích khi đọc/gọi API trước đó. Luồng gửi lại mới sử dụng signedPdfBase64, documentSha256 và representativeName đã được duyệt. Tài liệu đại diện cũ tiếp tục được lưu trong lịch sử.

## PayOS, Kafka và email

Mỗi hóa đơn có mã đơn PayOS bền vững trước khi gọi mạng. Khi timeout, thử lại dùng cùng mã đơn. Ràng buộc duy nhất giới hạn một ý định thanh toán mỗi doanh nghiệp/vận đơn.

Webhook được kiểm tra HMAC-SHA256 và đối chiếu trạng thái qua API PayOS. Khách chuyển nhiều lần chỉ được xác nhận khi tổng nhận khớp hóa đơn. Redirect frontend phục vụ quay lại giao diện. Quyết định PAID đến từ bước đối soát máy chủ.

Callback lặp chỉ ghi nhận chứng từ một lần. Outbox và inbox Kafka giữ công việc và chống xử lý trùng. Email hợp đồng phải được nhà cung cấp xác nhận gửi trước khi nhận bản ký gửi lại. Email thanh toán đi sau PAID. SENT ghi nhận nhà cung cấp chấp nhận gửi. Việc thư vào Inbox cần webhook giao nhận email.

## Cấu hình triển khai

Nhánh hiện hành dùng MySQL chung, migration `backend/db/mysql/V001–V013`. Các V061/V062 thuộc lịch sử PostgreSQL trước chuyển đổi; không chạy lại vào MySQL. Xem [flow hiện hành và giới hạn nghiệm thu](flows/README.md).

Cần cấu hình khóa PayOS, URL trả về/hủy, Kafka bootstrap servers, topic hợp đồng và payment evidence, dịch vụ email gửi thật, tên miền gửi được xác nhận và URL cổng khách hàng.

Khóa phải đặt trong secret manager. Endpoint nội bộ chỉ cho phép gateway và mạng dịch vụ truy cập. Webhook công khai qua HTTPS tại /api/v1/payments/webhook/payos.

Mẫu hợp đồng, thông tin pháp lý đơn vị vận tải và quy tắc đại diện cần được xác nhận trước khi phát hành cho khách hàng thật.

Tài liệu API PayOS chính thức được dùng để đối chiếu cấu trúc và chữ ký. https://payos.vn/docs/api/

## Email theo từng mốc

Các bước nhận đăng ký, duyệt/bổ sung doanh nghiệp và nhận/xác nhận/yêu cầu gửi lại hợp đồng đều phát sinh email theo trạng thái nghiệp vụ. Triển khai, cấu hình và trạng thái được mô tả trong EMAIL_NOTIFICATIONS.md.
