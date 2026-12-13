# Thông báo email nghiệp vụ

## Các email được triển khai

| Mốc nghiệp vụ | Email |
|---|---|
| Gửi đăng ký doanh nghiệp | Xác nhận hệ thống đã tiếp nhận, đang chờ xét duyệt |
| Duyệt đăng ký doanh nghiệp | Thông báo hồ sơ đã duyệt và bước hợp đồng hợp tác chính thức |
| Yêu cầu bổ sung đăng ký | Nêu nội dung cần bổ sung |
| Phát hành hợp đồng hợp tác | Email riêng kèm PDF hợp đồng hợp tác chính thức |
| Phát hành hợp đồng chuyến | Email riêng kèm PDF hợp đồng từng chuyến |
| Nhận bản hợp đồng có chữ ký | Xác nhận đã nhận bản gửi lại, đang chờ kiểm tra |
| Xác nhận bản hợp đồng gửi lại | Hợp tác thực hiện theo hiệu lực hợp đồng, hoặc tiếp tục thanh toán chuyến qua PayOS |
| Yêu cầu gửi lại hợp đồng | Nêu lý do cần ký/gửi lại |
| Thanh toán được đối soát | Email xác nhận kèm hợp đồng đã xác nhận và chứng từ thanh toán |

Email đăng ký doanh nghiệp gửi tới email tài khoản đã nộp hồ sơ. Email hợp đồng và thanh toán dùng liên hệ đã được xác minh trong hồ sơ doanh nghiệp. Nội dung đăng ký và xác nhận hợp đồng có trạng thái riêng.

## Lưu và xử lý công việc

Thay đổi nghiệp vụ và sự kiện email được lưu cùng giao dịch MySQL trên nhánh hiện hành. Mỗi sự kiện dùng ID của bản ghi lịch sử, giúp phân biệt các lần bổ sung hồ sơ hoặc gửi lại hợp đồng.

Thông báo nghiệp vụ đi qua business_email_outbox, Kafka, business_email_inbox và Brevo Transactional API. Topic mặc định ccadro.business.email.v1. Các email PDF hợp đồng và chứng từ thanh toán tiếp tục sử dụng outbox/inbox chuyên biệt hiện có.

Publisher chỉ đánh dấu PUBLISHED sau khi Kafka xác nhận. Broker lỗi giữ công việc PENDING để tiếp tục thử lại. Consumer dùng ID duy nhất để xử lý phát lại. Worker commit trạng thái PROCESSING trước khi gọi nhà cung cấp email. Yêu cầu gửi dùng idempotencyKey.

Nếu tiến trình dừng trong lúc gửi hoặc nhà cung cấp phản hồi không rõ ràng, công việc chuyển REVIEW_REQUIRED để đối soát. Lỗi lưu phản hồi sau khi nhà cung cấp đã nhận email giữ PROCESSING, sau thời hạn được chuyển kiểm tra thủ công. Các lỗi gửi xác định được thử lại có giới hạn. FAILED và REVIEW_REQUIRED có thể được quản trị gửi lại sau khi lưu tham chiếu đối soát.

Cần phối hợp cơ chế idempotency của nhà cung cấp và đối soát khi có lỗi giữa hai hệ thống. Thời hạn idempotency của nhà cung cấp cần được tính tới trước khi gửi lại thủ công.

## Trạng thái gửi

- PENDING đang chờ gửi hoặc chờ cấu hình.
- PROCESSING đang được một worker xử lý.
- SENT hoặc PROVIDER_ACCEPTED ghi nhận nhà cung cấp đã tiếp nhận và trả mã theo dõi.
- DELIVERED dành cho xác nhận giao nhận thực tế từ nhà cung cấp.
- REVIEW_REQUIRED cần đối soát trước khi gửi lại.
- FAILED đã hết số lần gửi lỗi tự động.

Phản hồi tiếp nhận SENT của email thanh toán được lưu PROVIDER_ACCEPTED. Chế độ kiểm thử giữ trạng thái mô phỏng. Phiên bản này chưa tích hợp webhook giao nhận thực tế từ Brevo.

## Cấu hình gửi thật

Đặt các giá trị trong secret manager của môi trường triển khai.

- CCADRO_BREVO_API_KEY
- CCADRO_EMAIL_SENDER, địa chỉ được Brevo chấp thuận
- CCADRO_EMAIL_SENDER_NAME, tên hiển thị doanh nghiệp
- CCADRO_EMAIL_MODE=AUTO hoặc LIVE
- CCADRO_CONTRACT_PORTAL_URL, URL HTTPS thật của cổng khách hàng

Cần xác minh người gửi hoặc tên miền trong tài khoản Brevo và hoàn tất bản ghi DNS theo hướng dẫn của nhà cung cấp. Cấu hình trong ứng dụng chỉ chứng minh đã có thông tin kết nối. Nhà cung cấp quyết định tiếp nhận yêu cầu gửi.

Cần Kafka bootstrap servers và topic nghiệp vụ. Các cấu hình tùy chọn gồm CCADRO_BUSINESS_EMAIL_TOPIC, CCADRO_BUSINESS_EMAIL_ENABLED, CCADRO_BUSINESS_EMAIL_POLL_MS, CCADRO_BUSINESS_EMAIL_MAX_ATTEMPTS, CCADRO_BUSINESS_EMAIL_RETRY_SECONDS và CCADRO_EMAIL_SCHEDULER_THREADS.

Áp dụng migration V063 trước khi chạy identity-service, payment-service và notification-service mới.

## Theo dõi trong giao diện

Quản trị mở Quản lý dữ liệu, Thông báo email doanh nghiệp để xem cấu hình còn thiếu, công việc trong inbox, lỗi và các sự kiện chờ Kafka. Khi cần gửi lại, quản trị đối soát nhà cung cấp, nhập biên bản và xác nhận xếp hàng lại.

API quản trị:

- GET /api/v1/notifications/email-jobs
- POST /api/v1/notifications/email-jobs/{id}/retry
- GET /api/v1/notifications/email/status

Endpoint retry yêu cầu providerChecked=true và evidenceReference. Chỉ email ở FAILED hoặc REVIEW_REQUIRED được xếp hàng lại. Email đã SENT được giữ nguyên. Các hành động gửi lại được lưu tại business_email_retry_audit.

Backend notification chỉ được truy cập trong mạng dịch vụ. Danh tính của API quản trị phải do gateway xác thực cung cấp.

## Tích hợp

Sử dụng Brevo Transactional API tại https://developers.brevo.com/reference/sendtransacemail

## Giữ công việc gửi PDF và phản hồi biên nhận bền vững

Email phát hành hợp đồng và biên nhận thanh toán cũng commit PROCESSING trước khi gọi nhà cung cấp. Công việc bị bỏ dở quá CCADRO_DOCUMENT_EMAIL_PROCESSING_TIMEOUT_SECONDS (mặc định 120 giây) chuyển REVIEW_REQUIRED. Lỗi lưu xác nhận sau khi gửi không tự động đưa công việc về PENDING.

Phản hồi trạng thái biên nhận dùng status_callback_pending trong inbox làm hàng đợi bền vững. Chỉ bỏ cờ sau khi Kafka xác nhận. Broker gián đoạn được thử lại, không gọi lại nhà cung cấp email. Trạng thái PROVIDER_ACCEPTED chỉ thể hiện nhà cung cấp đã nhận yêu cầu gửi.

Mọi phản hồi không đọc được sau khi gửi, kể cả timeout bị thư viện bọc trong lỗi giải mã, đều được đối soát. Chỉ phản hồi từ chối 4xx xác định được mới vào cơ chế thử lại có giới hạn, ngoại trừ 408, 409 và duplicate_parameter cần đối soát.

Xem [quy trình và giám sát vận hành](WORKFLOW_MONITORING.md).

Bảng email trong quản trị hiển thị chung email nghiệp vụ, PDF hợp đồng và biên nhận. Các bản ghi FAILED/REVIEW_REQUIRED chỉ được xếp hàng lại sau khi quản trị viên xác nhận đã đối soát và nhập tham chiếu. Lịch sử gửi lại tài liệu nằm trong document_email_retry_audit, gồm loại email, ID, tài khoản xử lý và bằng chứng. SENT/PROVIDER_ACCEPTED không được gửi lại qua thao tác này.
