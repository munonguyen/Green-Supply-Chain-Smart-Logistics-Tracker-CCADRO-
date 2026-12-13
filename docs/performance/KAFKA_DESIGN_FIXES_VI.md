# Sửa Kafka, relay và design system — 13/12/2026

Nhánh `fix/kafka-relays-and-design-system` kế thừa PR #9 (`fix/mysql-query-load-hardening`). Giữ 11 service nghiệp vụ, Gateway, Eureka, MySQL và bốn role chính. Không thêm broker search, service hoặc vai trò. Đây là sửa các rủi ro đã tái hiện trong audit, không phải chứng nhận production hay công suất nhiều người dùng.

## Kafka đang làm việc gì

| Luồng | Bên phát → bên nhận | Khi nào thành công |
|---|---|---|
| Cảnh báo lệch tuyến/sự cố | Tracking/Incident → outbox → Kafka → Notification SQL → SSE | Inbox + notification commit; SSE chỉ phát sau commit |
| Bằng chứng thanh toán | Payment outbox → Kafka → Notification inbox/email worker | Kafka ACK chỉ là đã nhận sự kiện; chưa đồng nghĩa email gửi thành công |
| Trạng thái email bằng chứng | Notification callback → Kafka → Payment | Phiên bản trạng thái ngăn callback cũ ghi đè mới |
| Thư hợp đồng/PDF | Payment contract outbox → Kafka → Notification inbox | Inbox chống trùng; provider được xử lý riêng |
| Thư doanh nghiệp | Identity/Payment ghi shared outbox → Notification relay → Kafka → inbox | Phát lại cùng ID; xử lý nhà cung cấp riêng |

Shipment Saga vẫn điều phối qua HTTP. Relay Shipment chỉ nhận `DISPATCH_ORDER` với `SHIPMENT_DISPATCHED`/`SAGA_COMPENSATED`, gửi HTTP đến Notification; `PUBLISHED` ở đây nghĩa HTTP đã được chấp nhận. CO₂, kho/hub và chat không biến thành Kafka Saga. Cảnh báo Tracking/Incident có HTTP dự phòng khi Kafka lỗi, mang **cùng event ID**; hai đường có thể cùng đến, inbox SQL chống lưu trùng.

## Các vấn đề đã xử lý

- **Cách ly outbox**: bỏ truy vấn JPA không lọc loại sự kiện của Shipment. Mỗi relay có scope cố định, SQL chỉ chọn hàng đến hạn theo `(next_attempt_at, created_at, id)`.
- **Không giữ giao dịch khi gửi mạng**: claim `READ_COMMITTED / REQUIRES_NEW / SKIP LOCKED`, commit, gửi mạng, rồi complete/fail có điều kiện theo token. Thay đổi trạng thái nghiệp vụ liên quan ở cùng giao dịch complete/fail. Worker hết lease không thể ghi đè worker mới.
- **Cảnh báo bền vững**: lưu outbox cùng giao dịch nghiệp vụ; bỏ tác vụ common-pool không kiểm soát. ID dựa trên nguồn, loại, reference ID, mức độ và đối tượng nhận. Reference ID phải là ID của lần phát sinh, không tái dùng cho một sự cố mới. Chưa có reference thì tạo ID ngẫu nhiên.
- **Consumer không nuốt lỗi DB**: lỗi tạm thời thử lại, lỗi vĩnh viễn vào DLT. Chỉ commit offset sau xử lý hoặc xác nhận gửi DLT. DLT không gửi được thì giữ bản tin gốc để thử lại. JSON legacy chưa có event ID dùng topic/partition/offset; payload mới giữ ID xuyên HTTP/Kafka.
- **Inbox cảnh báo**: claim ID và lưu notification trong cùng giao dịch; lỗi rollback cả hai. Unique event ID chống ghi trùng khi hai kênh/worker cùng đến. SSE sau commit là tín hiệu giao diện, không phải nguồn sự thật; mở lại phải đọc DB.
- **Callback email**: nhận việc ngắn, gửi ngoài giao dịch; token + status version giữ callback mới đang pending nếu có cập nhật trong lúc gửi.
- **Ngân sách mạng và payload**: Kafka max-block 3s, chờ ACK 5s; HTTP connect 2s/read 5s. Mặc định batch 5, lease 120s; kiểm tra lease tối thiểu `max(60, batch×15+30)` và batch 1–10. Consumer concurrency 2 (tối đa 16), topic mới 3 partition, key payment theo evidence ID để giảm điểm nóng theo khách hàng. Không thay partition của topic đã tồn tại.
- **Giới hạn bản tin**: kiểm tra UTF-8 tối đa 768 KiB trước khi phát, chừa khoảng cho envelope/header/DLT dưới giới hạn broker. Không cắt tài liệu; hàng quá lớn được giữ lỗi để sửa/giảm attachment hoặc đổi sang tham chiếu tài liệu. Không phải mọi PDF đều gửi được qua Kafka.
- **Phục hồi**: ADMIN mở trang Quan sát → “Cảnh báo và điều phối cần phát lại”, tải tối đa 50 hàng lỗi, ghi lý do rồi xếp hàng lại. API `/api/v1/notifications/relay/{kind}/{id}/retry` chỉ cho ba scope điều phối/cảnh báo và chỉ hàng lỗi; audit trong `relay_retry_audit`. Không reset trạng thái provider/thanh toán qua API này. Thư doanh nghiệp phát lỗi trước khi vào inbox có thể retry bằng API email hiện có và audit publication; email đã vào inbox vẫn bắt buộc đối soát provider trước khi gửi lại.

## Triển khai và phục hồi

1. Dừng các relay phiên bản cũ. Sao lưu DB và dữ liệu Kafka hiện có; áp dụng Flyway **V014** rồi triển khai đồng bộ các artifact mới. Không chạy Shipment cũ với shared outbox vì truy vấn cũ vẫn có thể lấy nhầm payment.
2. Cấu hình broker `KAFKA_LOG_DIRS=/var/lib/kafka/data`, named volume `KAFKA_VOLUME_NAME`, cluster ID cố định. **Nếu trước đây log nằm trong writable layer/anonymous volume, sao lưu và chuyển dữ liệu trước khi recreate broker lần đầu**. Mount volume mới không tự di chuyển lịch sử. Không xóa volume hay đổi cluster ID để chữa lỗi khởi động.
3. `bash scripts/kafka-topics.sh` chờ metadata rồi tạo 5 topic nguồn và 5 DLT chưa có. `setup.sh`/`dev-start.sh` gọi tự động. Không tự tạo topic từ producer; sai tên phải được phát hiện. Broker có listener nội bộ `kafka:29092`, listener host theo `KAFKA_PORT`.
4. Khởi động, theo dõi outbox pending/quá hạn/failed, inbox `REVIEW_REQUIRED`, DLT và consumer lag bằng công cụ quan sát hiện có. Sự kiện đang xử lý sau crash được nhận lại sau lease. Duplicates có thể xuất hiện sau timeout/crash; inbox là lớp bảo vệ. Audit không tuyên bố exactly-once xuyên mạng.
5. Publication lỗi có thể phát lại sau khi sửa nguyên nhân. `PROCESSING` email bị ngắt phải đối soát provider, không tự gửi lại mù. Rollback code không xóa schema/inbox; giữ relay Shipment cũ tắt. Chưa có công cụ generic tự sửa/replay mọi DLT; cần kiểm tra loại payload và inbox trước khi replay vận hành.

Compose vẫn **một broker, replication factor 1**, phù hợp dev/demo. Volume bảo vệ khi recreate container, không bảo vệ mất ổ đĩa/host. Chưa có HA đa broker, failover hay nghiệm thu tải dài hạn; batch 5 là giới hạn công việc mỗi poll, không phải số user tối đa.

## Design system và cấu trúc frontend

- Tập trung token root/theme và role console vào `design-tokens.css`; thêm spacing, kích thước control, layer và màu ngữ nghĩa.
- Dùng chung Button/Input/Select/Badge/DataTable, giữ props HTML, lỗi validation ARIA và chặn bấm khi busy. Áp dụng ở đăng nhập, đăng ký doanh nghiệp, duyệt đơn đăng ký, báo cáo carbon; phần còn lại chuyển dần theo tính năng.
- Modal dùng portal, tên/mô tả truy cập được, focus ban đầu, vòng Tab/Shift-Tab, Escape, trả focus và khóa nền/scroll. Hỗ trợ modal lồng nhau và dọn dẹp khi cây component bị unmount.
- Lazy load các route và ConsoleLayout, có Suspense/loading và error boundary; không tải tất cả màn hình khi mở public page.
- Tách 11 panel Customer và 3 panel Hub, model/helper dùng chung. Giữ đường import API tương thích. Driver/AuthContext và phần state điều phối của portal còn lớn; chưa thay toàn bộ CSS inline hay refactor mọi màn hình.

## Bằng chứng và giới hạn

Baseline được giữ nguyên trong [kafka-design-fixes/baseline](kafka-design-fixes/baseline); head baseline `9f4f44cb38207830ad85e524035f1bdfe07d4386`. [Kế hoạch query sau sửa](kafka-design-fixes/outbox-query-after.json) dùng 50.000 hàng giả trong schema audit độc lập: truy vấn cũ đọc 49.999 hàng để lấy 20; truy vấn claim mới dùng index `outbox_relay_ready`, đọc 5 hàng cho batch 5. Không so trực tiếp tốc độ hai batch khác nhau hoặc suy thành số user phục vụ được. Wall time phụ thuộc CPU đang chạy test; execution plan mới không sort/quét toàn hàng lịch sử.

Các test MySQL thật kiểm tra scope, hai worker, nhả khóa trước network, lease/token, rollback effects, backoff và alert enqueue cùng giao dịch. Test Kafka KRaft thật + MySQL chèn lỗi DB tại ranh giới service để kiểm tra chưa commit offset, thành công sau retry, lưu một notification khi gửi lại, DLT hỏng rồi phục hồi. Đây là fault injection có kiểm soát, không phải kiểm thử mất máy hoặc benchmark throughput. Test frontend kiểm tra hành vi nghiệp vụ cũ, controls/modal và thao tác phục hồi có lỗi/thành công. CI setup tạo resource riêng và kiểm tra marker Kafka còn sau khi recreate container trước khi khởi động 13 JVM + frontend.

Kết quả chạy hiện hành và kích thước bundle được lưu trong thư mục `kafka-design-fixes`; xem CI của PR cho artifact ứng với commit cuối. Không gửi email/provider thật, không dùng dữ liệu khách hàng và không tuyên bố độ chính xác CO₂e thực địa.

## Kết quả kiểm tra cục bộ

- MySQL thật: 6 ca queue (scope, cạnh tranh, lease, rollback, backoff, enqueue), 2 ca inbox cảnh báo, 1 ca callback; thêm 1 ca giới hạn payload UTF-8.
- Broker KRaft thật + MySQL: 2/2 ca offset/retry/DLT; không skip.
- 18/18 test của 6 file UI từng bị ảnh hưởng đã đạt khi chạy riêng; lint và production build đạt. CI là nguồn kết quả toàn bộ suite.
- Entry JavaScript: khoảng **323 KB raw / 95,8 KB gzip**, từ **3.169 KB raw / 793,8 KB gzip**, giảm khoảng **89,8% raw**. Đây chỉ là entry, không phải tổng tải khi mở mọi route hoặc chỉ số thời gian tương tác. Chunk route dùng bản đồ/routing còn khoảng 620 KB raw và có cảnh báo kích thước; không che cảnh báo bằng cách tăng ngưỡng.
- Dev-tool tests 13/13; 5 flow và hash ảnh hợp lệ.

Chi tiết: [test cục bộ](kafka-design-fixes/local-verification.json), [bundle sau sửa](kafka-design-fixes/frontend-bundle-after.json). PR bàn giao: [#10](https://github.com/munonguyen/Green-Supply-Chain-Smart-Logistics-Tracker-CCADRO-/pull/10), nối tiếp #9; CI trong PR xác định commit tương ứng.
