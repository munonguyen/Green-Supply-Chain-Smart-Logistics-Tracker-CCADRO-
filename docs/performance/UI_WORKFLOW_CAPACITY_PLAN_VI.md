# Kế hoạch giao diện, nghiệp vụ và kiểm soát tải

Ngày lập: 14/12/2026. Nền: nhánh `feat/reviewer-recruitment-quality`, commit `f0d7f83`. Giữ microservices, MySQL và năm role hiện có. Kế hoạch được lập trước khi sửa mã; kết quả thực hiện ghi riêng ở cuối tài liệu.

## Căn cứ và quyết định

- Gateway đã có Redis quota nhưng dùng fixed window, trả thời gian chờ nguyên một phút và dùng chung hạn mức đọc/ghi cho một tài khoản. Mặc định 5 lần đăng nhập/IP/phút làm nhiều người chung mạng bị chặn. Careers ghi hồ sơ và tra cứu đang dùng chung quota với đọc danh mục.
- Luồng tuyển dụng chặn hồ sơ đã đóng nhưng còn cho nhảy bước hoặc tiếp nhận trước vòng thẩm định. Careers còn một số fallback local ngoài chế độ demo. Header điều hành khởi tạo thông báo mẫu cả trong phiên thật.
- Console mặc định tối, theme sáng đã có nhưng cần thống nhất màu/độ tương phản giữa các panel; tiêu đề dài và trạng thái tải/lỗi cần rõ hơn. Trang Reviewer đã có bố cục đơn giản, có thể dùng làm chuẩn về khoảng cách và độ tương phản.
- Báo cáo `QUERY_HARDENING_RESULTS_VI.md` đo trên 50.000 vận đơn/thanh toán cho thấy tìm kiếm và burst còn nhiều 503, không đủ căn cứ công bố tải lớn. JOIN xuyên nghiệp vụ, transaction và yêu cầu đọc ngay sau ghi vẫn tồn tại.

| Giải pháp | Quyết định hiện tại | Lý do |
|---|---|---|
| Rate limiter phân tán | Triển khai Redis token bucket, thời gian từ Redis, Lua nguyên tử | Dùng lại Redis; nhiều Gateway dùng chung quota, giới hạn burst và trả thời gian chờ thực |
| Sharding MySQL | Chưa triển khai | Chưa chứng minh write/size vượt một primary; phải xử lý ownership, JOIN/FK và transaction xuyên shard trước |
| MySQL read replica | Chưa đưa vào đường đọc nghiệp vụ | Có read-after-write, quyền và trạng thái thanh toán/điều phối cần dữ liệu primary; chưa có đo lag hoặc kế hoạch vận hành failover |
| Replica ứng dụng | Đã kiểm chứng hai tiến trình Gateway thật dùng chung Redis; chưa nhân bản cả stack Cloud | Stateless Gateway có thể scale sau LB; pool DB và upstream vẫn là giới hạn, thêm JVM không tự tăng sức chứa DB |
| Kafka replication | Giữ RF=1 cho demo một broker | RF=3/minISR=2 chỉ phù hợp khi có ba broker trên các failure domain độc lập; không cấu hình giả ba replica trên một broker |

## P1 — Giao diện và luồng ghi đúng

1. Làm gọn console, sidebar/header, tiêu đề, bảng và biểu mẫu. Theme sáng/tối phải hoạt động đúng, focus rõ, mobile không tràn ngang toàn trang; bảng rộng có vùng cuộn riêng.
2. Không hiển thị thông báo mẫu hoặc nhận hồ sơ local trong phiên thật khi backend lỗi. Phân biệt loading, empty và error; chỉ thông báo thành công sau phản hồi server.
3. Màn hình tài xế của khách hàng phải dùng đúng `id` từ API phân trang; thiếu thông tin thì báo chưa cung cấp, không điền giả điểm/chuyến/SLA/giấy tờ. Khách xem hồ sơ được phân công và gửi đánh giá; không dùng màn hình này để cấp hoặc điều phối tài xế.
4. Tuyển dụng: `SUBMITTED → SCREENING → INTERVIEW_OR_DRIVE_TEST → COMPLIANCE_CHECKING → APPROVED_ONBOARDED`. Cho sửa ghi chú tại bước hiện tại; từ chối/rút hồ sơ từ bước chưa đóng. Tiếp nhận phải ở bước thẩm định và tài xế phải thực sự đạt lái thử; không dùng checkbox tiếp nhận để bỏ qua bước này.
5. Giữ khóa/version ở các đường ghi và kiểm tra lại cấp tài khoản/feedback đồng thời. Không thay đổi công thức CO₂ trong đợt này; vẫn là ước tính từ nhiên liệu khai báo.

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
- Redis thật: hai instance chia quota; burst, refill, chờ, key isolation, hết TTL và Redis lỗi; kiểm tra telemetry ghi và lịch sử đọc theo ID, read/write và careers tách đúng nhóm.
- Browser Chromium/WebKit: console, vận đơn, tuyển dụng, Reviewer ở desktop/mobile; đối chiếu dữ liệu và trạng thái lỗi/quota. Không coi WebKit Cloud là Safari macOS.
- Chạy thử tải có giới hạn trên quota và endpoint đại diện, lưu cả thất bại và cấu hình. Không tuyên bố chịu được số người dùng production chưa đo.
- Chia commit theo kế hoạch, backend/limiter, UI và bằng chứng; mở PR kế thừa #13, không merge hoặc sửa ngày commit cũ.

## Kết quả thực hiện

Đã thực hiện P1/P2 và phần kiểm chứng P4. P3 giữ nguyên quyết định chưa shard và chưa đưa read replica vào đường đọc. Kế hoạch được commit trước mã triển khai (`598b016`); không tạo lịch sử hồi tố.

- Console: nền sáng mặc định, giữ lựa chọn theme đã lưu, tiêu đề ngắn, bảng công việc trước bản đồ, chỉ mount bản đồ sau khi mở. Header/mobile và trạng thái tải/rỗng/lỗi rõ hơn. Giao diện khách xem tài xế dùng đúng ID API, không tự tạo số chuyến/điểm/CCCD; không đưa điều phối/cấp tài khoản vào màn hình này.
- Tuyển dụng kiểm tra bước chuyển ở backend, không chỉ ẩn nút ở UI. Tiếp nhận tài xế không bỏ qua lái thử. Lỗi backend không tạo hồ sơ local trong phiên thật. Khóa hàng User khi xác thực giữ đủ bộ đếm sai mật khẩu khi các yêu cầu đồng thời. Truy vấn username/email chính xác dùng index; nhánh tương thích khác kiểu chữ chỉ tìm ID rồi khóa hàng theo ID, không nạp entity chưa khóa vào persistence context hoặc khóa toàn bộ kết quả quét LOWER().
- Redis token bucket phân tán, tách ngân sách đọc/ghi và các route công khai; trả thời gian chờ thực, header quota và HTTP 429. Redis lỗi trả 503. UI đếm ngược, không tự gửi lại thao tác ghi. Kết quả ghi không rõ do mất mạng yêu cầu tải lại đối chiếu trước khi gửi đánh giá tiếp.
- Harness hỗ trợ port offset, kiểm tra cổng trước khi khởi tạo; bộ kiểm thử nghiệp vụ chạy ở cổng/DB riêng và không dừng web đang bàn giao.

| Kiểm chứng | Kết quả | Phạm vi |
|---|---|---|
| Gateway Java | 47 test đạt, không skip | Redis thật: tính nguyên tử, refill, TTL, isolation, lỗi Redis và chính sách route |
| Identity Java | 61 test đạt | Quyền, tuyển dụng, tiếp nhận và regression Identity |
| API/MySQL nghiệp vụ | 184 kiểm tra đạt | Fixture tổng hợp riêng; OSRM replay; quota tắt **chỉ ở fixture nghiệp vụ** để tách kiểm tra admission |
| HTTP hai Gateway thật | 21 kiểm tra đạt | Quota bật, cùng Redis, refill, read/write isolation, khóa đăng nhập đồng thời |
| Login khác kiểu chữ | 7 kiểm tra HTTP/MySQL đạt | Username/email khác kiểu chữ vẫn vào đúng tài khoản; năm lần sai đồng thời cùng tăng một hàng DB; không vượt lockout |
| Chromium/WebKit | 54 kiểm tra đạt | Phiên thật, màn hình 1440/390/320 px, không tràn trang; WebKit Cloud không phải Safari macOS |
| Frontend | Lint đạt, 315 test/71 file đạt, production build đạt | Có cảnh báo React act()/Router và kích thước chunk cũ; không phải lỗi kiểm thử |
| Sơ đồ | 6 sơ đồ hợp lệ | Kiểm tra source, cạnh và hash SVG/PNG bằng script |

Bài thử tải nhỏ: 20 yêu cầu profile đồng thời, **4 tài khoản tổng hợp**, hai Gateway cùng máy Cloud, DB demo ít dữ liệu: 20/20 HTTP 200, 0,940 giây, p95 thành công 910,29 ms, 21,29 phản hồi hợp lệ/giây. Đây không phải 20 người dùng độc lập hay sức chứa production, cũng chưa chạy lại benchmark search 50.000 vận đơn. Gateway thứ hai đã dừng sau kiểm tra; web chính vẫn chạy.

[Bằng chứng HTTP](capacity-control/evidence/gateway-http.json), [browser](capacity-control/evidence/browser-ui.json), [đăng nhập khác kiểu chữ](capacity-control/evidence/case-insensitive-login.json), [nghiệp vụ](capacity-control/evidence/business-regression.json). Bằng chứng ghi commit nền + working tree dirty đúng thời điểm chạy; không đổi thành SHA cuối để giả vờ đã kiểm thử một commit khác.

Các giới hạn còn lại: chưa có SLA tải mục tiêu hoặc kết quả production, chưa nghiệm thu mất máy/failover; MySQL/Redis/Kafka demo vẫn có điểm lỗi đơn. Phải xử lý/đo lại bottleneck search và pool từ báo cáo trước trước khi công bố tải lớn. Không có kết nối thanh toán/email/GPS thực địa trong fixture. CO₂ vẫn là ước tính từ nhiên liệu khai báo, không phải độ chính xác CO₂e đã chứng minh ngoài thực địa.
