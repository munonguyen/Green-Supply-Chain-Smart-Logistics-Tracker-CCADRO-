# Kế hoạch giao diện, nghiệp vụ và kiểm soát tải

Ngày lập: 14/12/2026. Nền: nhánh `feat/reviewer-recruitment-quality`, commit `f0d7f83`. Giữ microservices, MySQL và năm role hiện có. Kế hoạch được lập trước khi sửa mã; kết quả thực hiện ghi riêng ở cuối tài liệu.

## Căn cứ và quyết định

- Gateway đã có Redis quota nhưng dùng fixed window, trả thời gian chờ nguyên một phút và dùng chung hạn mức đọc/ghi cho một tài khoản. Mặc định 5 lần đăng nhập/IP/phút làm nhiều người chung mạng bị chặn. Careers ghi hồ sơ và tra cứu đang dùng chung quota với đọc danh mục.
- Luồng tuyển dụng chặn hồ sơ đã đóng nhưng còn cho nhảy bước hoặc tiếp nhận trước vòng thẩm định. Careers còn một số fallback local ngoài chế độ demo. Header điều hành khởi tạo thông báo mẫu cả trong phiên thật.
- Console dùng palette tối cố định dù đã có công tắc theme; tiêu đề dài và trạng thái tải/lỗi cần rõ hơn. Trang Reviewer đã có bố cục đơn giản, có thể dùng làm chuẩn về khoảng cách và độ tương phản.
- Báo cáo `QUERY_HARDENING_RESULTS_VI.md` đo trên 50.000 vận đơn/thanh toán cho thấy tìm kiếm và burst còn nhiều 503, không đủ căn cứ công bố tải lớn. JOIN xuyên nghiệp vụ, transaction và yêu cầu đọc ngay sau ghi vẫn tồn tại.

| Giải pháp | Quyết định hiện tại | Lý do |
|---|---|---|
| Rate limiter phân tán | Triển khai Redis token bucket, thời gian từ Redis, Lua nguyên tử | Dùng lại Redis; nhiều Gateway dùng chung quota, giới hạn burst và trả thời gian chờ thực |
| Sharding MySQL | Chưa triển khai | Chưa chứng minh write/size vượt một primary; phải xử lý ownership, JOIN/FK và transaction xuyên shard trước |
| MySQL read replica | Chưa đưa vào đường đọc nghiệp vụ | Có read-after-write, quyền và trạng thái thanh toán/điều phối cần dữ liệu primary; chưa có đo lag hoặc kế hoạch vận hành failover |
| Replica ứng dụng | Kiểm chứng chia sẻ quota giữa hai instance limiter; chưa tự nhân bản cả stack Cloud | Stateless Gateway có thể scale sau LB; pool DB và upstream vẫn là giới hạn, thêm JVM không tự tăng sức chứa DB |
| Kafka replication | Giữ RF=1 cho demo một broker | RF=3/minISR=2 chỉ phù hợp khi có ba broker trên các failure domain độc lập; không cấu hình giả ba replica trên một broker |

## P1 — Giao diện và luồng ghi đúng

1. Làm gọn console, sidebar/header, tiêu đề, bảng và biểu mẫu. Theme sáng/tối phải hoạt động đúng, focus rõ, mobile không tràn ngang toàn trang; bảng rộng có vùng cuộn riêng.
2. Không hiển thị thông báo mẫu hoặc nhận hồ sơ local trong phiên thật khi backend lỗi. Phân biệt loading, empty và error; chỉ thông báo thành công sau phản hồi server.
3. Tuyển dụng: `SUBMITTED → SCREENING → INTERVIEW_OR_DRIVE_TEST → COMPLIANCE_CHECKING → APPROVED_ONBOARDED`. Cho sửa ghi chú tại bước hiện tại; từ chối/rút hồ sơ từ bước chưa đóng. Tiếp nhận phải ở bước thẩm định và tài xế phải thực sự đạt lái thử; không dùng checkbox tiếp nhận để bỏ qua bước này.
4. Giữ khóa/version ở các đường ghi và kiểm tra lại cấp tài khoản/feedback đồng thời. Không thay đổi công thức CO₂ trong đợt này; vẫn là ước tính từ nhiên liệu khai báo.

## P2 — Chính sách rate limiter

Các giá trị sau là cấu hình khởi điểm để kiểm thử, không phải cam kết thông lượng. Đơn vị refill trên cửa sổ 60 giây; burst là số token tối đa tích lũy.

| Nhóm | Khóa | Refill/phút | Burst |
|---|---|---:|---:|
| Đăng nhập | IP đã xác minh | 30 | 15 |
| Đăng ký | IP đã xác minh | 5 | 3 |
| Refresh | IP đã xác minh | 60 | 20 |
| Careers danh mục | IP đã xác minh | 120 | 30 |
| Careers nộp hồ sơ | IP đã xác minh | 10 | 3 |
| Careers tra cứu | IP đã xác minh | 30 | 5 |
| Đọc API đã đăng nhập | Username từ token đã xác thực | 120 | 30 |
| Ghi nghiệp vụ | Username đã xác thực | 60 | 15 |
| Ghi kiểm duyệt/chất lượng | Username đã xác thực | 20 | 5 |
| Telemetry | Principal/thiết bị tương ứng | 600 | 100 |
| Webhook | IP + xác thực chữ ký hiện có | 120 | 30 |
| Edge chung | IP đã xác minh | 12.000 | 1.000 |

- Tách đọc/ghi để polling không dùng hết quota thao tác. Xác định nhóm bằng method và route cố định, không đưa path/username thô vào metric. Redis key dùng hash, có TTL theo thời gian nạp đầy bucket.
- Redis TIME là nguồn thời gian; không dùng giờ do client truyền. Trả 429 cùng `Retry-After`, limit/remaining và thông báo ngắn. Redis lỗi trả 503; không chuyển sang bộ đếm local làm mất quota toàn cụm.
- Giữ kiểm tra IP proxy đáng tin, body/URI cap, bulkhead, kiểm tra quyền và lockout tài khoản ở Identity. Đo và kiểm tra race của bảo vệ đăng nhập nếu tăng quota IP.
- UI tôn trọng thời gian chờ; không tự thử lại POST/PATCH hoặc biến lỗi quota thành kết quả demo. Chỉ chạy polling/GET khi hết thời gian chờ và tab đang hiển thị.

## P3 — Điều kiện mở rộng dữ liệu

Chưa bật sharding/replica là một quyết định triển khai có chủ đích. Trước khi mở rộng:

1. Đo cùng một dataset, cấu hình và phiên bản: HTTP hợp lệ/giây, p95 riêng thành công, tỷ lệ 429/503, pool wait, DB CPU/I/O/locks, dung lượng, Kafka lag. Loại lỗi bị chặn không được tính như throughput nghiệp vụ thành công.
2. Ưu tiên truy vấn có index, phân trang, giảm COUNT/polling và read model trước. Giữ tổng ngân sách kết nối: số service instance × max pool + worker/admin dưới `max_connections` với phần dự phòng.
3. Chỉ thí điểm read replica cho báo cáo độc lập khi primary bị tải đọc chi phối sau tối ưu và xác định được mức stale chấp nhận. Auth, cấp tài khoản, điều phối, thanh toán và read-after-write vẫn primary. Phải có đo lag, ngưỡng ngắt đường đọc replica, kiểm tra restore/failover và RPO/RTO do chủ hệ thống chốt. Replication không thay backup.
4. Chỉ đề xuất shard khi primary tối ưu vẫn không đạt tải ghi/dung lượng mục tiêu đã đo. Cần khóa shard ổn định theo tenant, owner rõ, phương án query/unique/idempotency xuyên shard, migration/rebalance và rollback được thử. Không shard theo role hoặc theo ngày tùy tiện.

## P4 — Nghiệm thu và bàn giao

- Chạy regression phù hợp Identity/Gateway, frontend lint/test/build và các luồng API/MySQL hiện có trên dữ liệu tổng hợp riêng.
- Redis thật: hai instance chia quota; burst, refill, chờ, key isolation, hết TTL và Redis lỗi; kiểm tra route telemetry có ID, read/write và careers tách đúng nhóm.
- Browser Chromium/WebKit: console, vận đơn, tuyển dụng, Reviewer ở desktop/mobile; đối chiếu dữ liệu và trạng thái lỗi/quota. Không coi WebKit Cloud là Safari macOS.
- Chạy thử tải có giới hạn trên quota và endpoint đại diện, lưu cả thất bại và cấu hình. Không tuyên bố chịu được số người dùng production chưa đo.
- Chia commit theo kế hoạch, backend/limiter, UI và bằng chứng; mở PR kế thừa #13, không merge hoặc sửa ngày commit cũ.

## Kết quả thực hiện

Chưa điền: cập nhật sau khi triển khai và kiểm chứng xong, kèm các giới hạn còn lại.
