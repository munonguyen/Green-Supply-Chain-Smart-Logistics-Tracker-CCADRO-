# Sửa luồng nghiệp vụ và hợp đồng HTTP trước khi gắn domain

Tài liệu này bổ sung [các hồi quy public đã sửa](PUBLIC_READINESS_REGRESSIONS_VI.md). Giữ Gateway/Eureka, 11 service nghiệp vụ, MySQL và năm role. Không thay DNS, không gửi SMS/email thật hoặc thực hiện giao dịch tiền thật.

## Các lỗi được xử lý

| Vấn đề | Cách sửa |
|---|---|
| Khách hàng thấy xóa thành công dù backend từ chối | Bỏ thao tác archive/restore và bộ lọc thùng rác không được hỗ trợ ở Customer live. Không mở quyền Admin cho Customer. Hook `useDemoArchives` chỉ đọc/ghi cờ local khi là danh tính demo; callback cũng kiểm tra điều kiện này. |
| Nút ký SHA-256 gọi API đã ngừng sử dụng | Nút mở hồ sơ thẩm định PDF. API ký cũ trả **410** khi caller được phép truy cập endpoint. Không kích hoạt hợp đồng bằng hash người dùng nhập. |
| Không có SMTP thì không nộp được hợp đồng | Customer nhận PDF và xác nhận nhận qua cổng; SHA-256 tính từ chính byte tải về. Server đối chiếu chủ sở hữu và phiên bản, lưu biên nhận bất biến/idempotent. Nộp bản ký yêu cầu email đã SENT **hoặc** biên nhận của chính người nộp và đúng hash. Không đổi email thành SENT giả. |
| Kafka tắt auto-create nhưng thiếu topic khi cài mới | Release tạo và kiểm tra đủ topic nghiệp vụ/DLQ trước khi chạy ứng dụng. Cùng một hàm được dùng trong nghiệm thu image. Sai cấu hình, thiếu broker hoặc sai layout làm release dừng trước bước mở ingress mới. |
| Operator đọc được hồ sơ tuyển dụng trực tiếp qua Identity | `@PreAuthorize` của Identity chỉ cho ADMIN/REVIEWER trên cả danh sách, phân trang và xử lý hồ sơ; kiểm tra cả Gateway và service trực tiếp. |
| Framework error hoặc SQL integrity có thể bị catch-all đổi thành 500 | Advice dùng chung giữ HTTP và các header giao thức; SQL integrity trả 409, lỗi hạ tầng tạm thời trả 503 kèm Retry-After. Không trả SQL/request body riêng tư. |
| Danh sách tuyển dụng/nhân sự lỗi 500 khi không chọn chi nhánh | Tra cứu tên chi nhánh xử lý null đúng nghĩa trường tùy chọn, không gọi `Map.of().get(null)`. Thêm kiểm thử hồi quy cho cả hai danh sách. |
| Nhãn hợp đồng mặc định gây hiểu nhầm về chứng nhận/đội xe/phát thải | Dùng nhãn tham chiếu GLEC/ISO; xe và seal chưa gán được hiển thị đúng. Mục tiêu CO₂ chỉ lấy từ điều khoản hợp đồng, không lấy ước tính của chuyến làm cam kết hoặc hiển thị CO₂e bằng 0 khi thiếu dữ liệu. |
| Không có khấu trừ SLA bị mô tả thành “100% đạt” | Hiển thị số tiền khấu trừ ghi nhận; mục tiêu SLA vẫn mang nhãn cam kết, không suy ra kết quả đo. |

## Luồng nhận hợp đồng qua cổng

1. Doanh nghiệp được xác minh; Customer tạo hợp đồng DRAFT.
2. Admin phát hành PDF bất biến. Email vẫn là thông báo tùy cấu hình provider.
3. Customer tải PDF, xác nhận `POST /contracts/{number}/verification/receipt` với `documentSha256`.
4. Service kiểm tra CUSTOMER, doanh nghiệp sở hữu, khóa bản phát hành và đối chiếu hash. Repository custom ghi `contract_portal_receipts`; migration V019 chỉ bổ sung bảng, không sửa migration cũ.
5. Customer nộp PDF bản ký. Server kiểm tra người đại diện, tài liệu, phiên bản và bằng chứng nhận. Hợp đồng vẫn DRAFT, hồ sơ PENDING_REVIEW.
6. Một Admin khác người phát hành/người nộp đối chiếu chữ ký, nội dung và biên bản độc lập rồi duyệt hoặc yêu cầu bổ sung. Chỉ bước duyệt hợp lệ kích hoạt hợp đồng.

Biên nhận chứng minh thao tác nhận tài liệu của tài khoản, không chứng minh người nhận đã đọc hoặc thay cho chữ ký. Phân tích PDF/chữ ký chỉ hỗ trợ thẩm định; phương pháp duyệt vẫn là `MANUAL_INDEPENDENT_REVIEW`, chưa phải kiểm chứng PKI tự động. Tình huống kiểm thử dùng hồ sơ và quyết định giả lập, không chứng nhận giá trị pháp lý của PDF thử.

Controller chỉ bind/validate/delegate/wrap response. DTO request nằm trong `dto/request`; kiểm tra an toàn PDF trong `validation/ContractPdfValidator`; SQL trong `repository/custom`. Không đưa JDBC, phân nhánh nghiệp vụ hoặc catch lỗi tổng quát vào controller.

## Hợp đồng HTTP

| HTTP | Trường hợp |
|---|---|
| 200 | Đọc dữ liệu, lệnh thành công/idempotent, nhận lại biên nhận đã lưu. Một số API CRUD cũ giữ 200 để tương thích. |
| 201 | Tạo hợp đồng hoặc giao dịch thanh toán mới. Tạo công nợ Net-30 cũng trả 201, không có nghĩa đã nhận tiền. |
| 400 | JSON không đọc được, sai kiểu/thiếu trường, hash sai định dạng, PDF không hợp lệ. Mã body Identity cho JSON sai giữ `1004`. |
| 401 | Thiếu/hết hạn/thu hồi credential. Không dùng 403 thay cho chưa đăng nhập. |
| 403 | Có xác thực nhưng sai role/chủ sở hữu, Origin refresh không hợp lệ. Kiểm tra quyền có thể diễn ra trước kiểm tra body. |
| 404 | Route/tài nguyên không tồn tại với caller được phép kiểm tra. Đã sửa các lookup phép đo/hồ sơ năng lượng/xe trả nhầm 422. |
| 405 | Sai phương thức trên route tồn tại; giữ header `Allow`. |
| 406 / 415 | Không có kiểu biểu diễn phù hợp / Content-Type không hỗ trợ. |
| 409 | Hash phiên bản cũ, trạng thái chuyển không hợp lệ trong luồng thẩm định, duyệt lặp, SQL ràng buộc/duplicate. |
| 410 | Luồng ký hợp đồng nhanh đã ngừng; dùng hồ sơ PDF. Sai quyền vẫn trả 403 trước. |
| 413 | Gateway giới hạn body; không vô hiệu hóa để nhận upload không giới hạn. |
| 422 | Quy tắc nghiệp vụ từ chối nội dung hợp lệ về cú pháp, ví dụ không đủ dữ liệu để xuất báo cáo carbon. Các mã nghiệp vụ cũ được giữ khi phù hợp. |
| 429 | Vượt quota, kèm Retry-After; cơ chế Redis đã có được giữ nguyên. |
| 503 | DB/query timeout hoặc hạ tầng tạm thời không sẵn sàng; kèm Retry-After khi có thể thử lại. |
| 500 | Lỗi máy chủ không dự kiến; không làm lộ SQL, endpoint nội bộ hay credential. |

Không biến tất cả lỗi thành 200 và không trả success khi chỉ thay đổi localStorage. Bộ hồi quy HTTP chạy trên cả 11 JVM nghiệp vụ; Gateway vẫn được phép chặn request chưa xác thực/sai quyền trước downstream.

## Kafka cho pilot một broker

`scripts/deployment/kafka_topics.py` tạo 3 partition/topic, replication factor 1 đúng với một broker hiện có. Bao gồm payment evidence, emergency notifications, payment email status, contract mail, business email và các DLQ tương ứng. Tên override được kiểm tra và truyền đồng bộ vào Compose. Topic hiện hữu khác layout làm phát hành dừng; không tự repartition hoặc giảm replication của dữ liệu đang chạy.

Nghiệm thu image kiểm tra một sự kiện thật: API phát hành hợp đồng → commit outbox → Payment publisher → Kafka → Notification inbox. Sandbox phải giữ email chưa SENT. Kiểm tra codec riêng không thay thế kiểm tra pipeline nghiệp vụ này. Pilot chưa có HA; replication/sharding cần kế hoạch khác khi có yêu cầu tải/độ sẵn sàng được đo.

## Cổng nghiệm thu

- Maven verify, gồm MySQL/Redis và các bài Kafka bật rõ bằng opt-in; build lại thư viện dùng chung trong từng boot JAR.
- Frontend lint/test/build; hồi quy hook chặn archive local ở live và lỗi API nhận tài liệu.
- `scripts/verify-simple-carbon.py --business-guards`: bao gồm `domain-readiness-regressions.py` với ma trận role trực tiếp/Gateway, HTTP, receipt đồng thời, PDF, nộp lại và thẩm định độc lập.
- Có thể bật `E2E_BROWSER_REGRESSIONS=true` với Playwright/Chromium và frontend đã build để chạy `domain-browser-regressions.py`: đăng nhập thật, bỏ qua cờ rác cũ, API receipt lỗi không mở form, tải PDF và ghi receipt thành công.
- Nghiệm thu image/HTTPS và quét High/Critical phải xanh tại đúng HEAD phát hành. Bằng chứng CI cũ không thay thế kết quả của commit mới.

Sau các cổng trên, máy đích vẫn cần DNS/TLS, firewall, secrets, backup/khôi phục ngoài máy và đo tải. Chưa thực hiện các thao tác này chỉ bằng việc hoàn thành kiểm thử mã nguồn.
