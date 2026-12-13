# Sửa query MySQL, phân trang và xử lý tải đồng thời

Bản này triển khai các điểm nghẽn đã đo trong [báo cáo trước](QUERY_CONCURRENCY_REVIEW_VI.md). Giữ 11 service nghiệp vụ, Gateway, Eureka và bốn vai trò chính. Dự án hiện chưa chạy Elasticsearch; tìm kiếm trực tuyến dùng MySQL.

**Kết luận:** các lỗi query lặp, phân trang hub, đường ghi đi vòng và phản hồi quá tải đã được sửa. Bài burst sau sửa vẫn có nhiều HTTP 503 và độ trễ cao; chưa đạt nghiệm thu tải lớn. Không dùng việc chuyển lỗi 500 thành 503 để tuyên bố tăng năng lực xử lý.

## Thay đổi đã triển khai

- **Vận đơn:** đưa điều kiện khách hàng vào phần tìm text, bỏ các ID container trống không thể liên kết; thay `IN (… UNION …)` bằng JOIN tập ID được materialize một lần cho từng từ khóa. Giữ quy tắc liên kết container bằng ID trước, mã vận đơn khi ID trống; giữ AND giữa các từ khóa, quyền khách hàng và soft delete.
- **Thanh toán:** dùng index theo khách hàng cho trang thuộc khách hàng và index trạng thái xóa cho trang quản trị. `%term%` vẫn là tìm chuỗi con; hệ thống không gọi đây là FULLTEXT hoặc tìm kiếm bằng Elasticsearch.
- **Trang vận đơn sâu:** API no-count trả `nextCursor`; giao diện lưu mốc để đi tiếp/quay lại theo `(created_at,id)`. SQL dùng điều kiện seek thay OFFSET khi có mốc. Con trỏ không chứa quyền; các điều kiện khách hàng/trạng thái/từ khóa vẫn áp dụng. API offset và tổng chính xác cũ còn tương thích.
- **Phân trang:** API hiện có vẫn mặc định trả tổng chính xác. `includeTotal=false` chỉ đọc `size+1`, trả tối đa `size` dòng, xác định `hasNext`, không chạy COUNT và không tự đặt tổng bằng số dòng trang. Giao diện dùng chế độ này và ghi rõ số dòng trên trang khi chưa có tổng. Các KPI riêng vẫn lấy từ API tổng hợp.
- **Giới hạn tìm kiếm:** tối đa 200 ký tự và 32 từ. Chuỗi nhiều từ rất ngắn trước đây có thể tạo hơn 61 bảng trong JOIN, vượt giới hạn MySQL; nay bị từ chối 400 trước khi tạo SQL. Giới hạn thời gian SELECT vẫn áp dụng cho truy vấn hợp lệ.
- **Gateway:** tách IP của API đã bảo vệ (`GATEWAY_PEER_REQUESTS=12000/phút`) khỏi API careers công khai (`300/phút`). Hạn mức mỗi tài khoản vẫn 120/phút; đăng nhập, đăng ký, refresh, webhook và thiết bị giữ chính sách riêng. Bulkhead mặc định được khai báo rõ 128 lời gọi đồng thời cho từng tên upstream; đầy chỗ trả 503 cùng `Retry-After`, không thành lỗi 500 và không tự làm hỏng circuit breaker. Đây là trần nhận việc, không phải cam kết thông lượng.
- **Identity:** lấy user cùng role/permission trong một SELECT; kiểm tra session và quyền hiện tại vẫn thực hiện cho mỗi request. Đã thử thu hồi session và đổi role sau khi phát token.
- **Chat:** RowMapper chỉ ánh xạ dòng, không mượn thêm kết nối khi ResultSet chính còn mở. Đọc thành viên, read-state và reaction theo nhóm sau query chính; trang tin nhắn dùng ba query thay vì thêm hai query cho mỗi dòng. Kiểm tra gửi trùng song song chạy sáu worker với pool hai kết nối, giữ ràng buộc chỉ một tin nhắn/initial read được commit.
- **Kafka/giám sát:** sửa factory để giữ bean khi dừng listener; khi tắt Kafka, không khởi động listener/quan sát/metadata. Bộ đo lag riêng cũng không tạo Admin client; khi bật, client chỉ sống trong một lần thăm dò có thời hạn và được đóng. Trạng thái `DISABLED` không được trình bày thành lag bằng 0.
- **MySQL:** pool mỗi service tối đa 6, tối thiểu 1, chờ lấy kết nối tối đa 2 giây; mỗi kết nối đặt `MAX_EXECUTION_TIME=3000` cho SELECT. Quá hạn đọc/thiếu kết nối trả lỗi có thể thử lại; không trả lỗi SQL chi tiết. Giới hạn SELECT không phải thời hạn tổng của giao dịch ghi.
- **Hub:** thêm `GET /workspace/page`, phân trang độc lập sáu danh sách; mặc định 20 dòng/danh sách, tối đa 100. Bộ lọc hub/shipper/trạng thái/từ khóa chạy trước LIMIT trong SQL. Các tổng KPI lấy trên toàn bộ hub/shipper đang chọn, độc lập trang và từ khóa. Thêm `GET /items/{code}` có kiểm tra quyền để quét mã ở ngoài trang hiện tại. `/workspace` đầy đủ còn lại để tương thích và đã đánh dấu deprecated.
- **Giao diện hub:** tìm kiếm chờ 300 ms, gộp các lần đọc đang chạy, hủy và bỏ qua phản hồi từ bộ lọc/phiên cũ, tải mới sau lệnh ghi, gộp SSE theo 250 ms; polling 30 giây và tạm ngưng khi tab ẩn. Không giữ nguyên danh sách cũ rồi gọi đó là dữ liệu mới sau lỗi.
- **Tài chính trên giao diện live:** hiển thị số dư và phiếu đã lưu từ DB; phân biệt biên nhận chờ xác nhận với đã xác nhận. Không tính thu nhập/thưởng cả ca bằng số kiện trên trang. Nút lập phiếu yêu cầu backend tính trên dữ liệu đầy đủ.
- **Ghi hub:** khóa shipper rồi khóa các kiện theo thứ tự ổn định; kiểm tra lại phân công sau khi lấy khóa. Hai shipper khác nhau không dùng chung mutex của cả hub. Giao dải mã vẫn khóa hub để ngăn chồng lấn phân công, khóa shipper rồi chỉ khóa dải kiện liên quan. Đối soát tiền và kết ca vẫn đọc đầy đủ hàng của shipper, không sử dụng trang hiển thị làm căn cứ hạch toán. Mỗi lần batch scan nhận tối đa 100 mã.
- **Một luồng ghi chuẩn:** năm API Asset cũ về auto-dispatch, assign, status, xóa và khôi phục kiện trả HTTP 410, tránh đi vòng qua quyền và khóa của hub. Tài khoản live dùng giao dải mã tại hub; tự gợi ý phân công cũ chỉ còn trong demo. Các service chính vẫn giữ nguyên.

Migration mới: [`V013__hub_bounded_queries.sql`](../../backend/db/mysql/V013__hub_bounded_queries.sql), thêm cột tìm kiếm và index theo hub, shipper, thời gian/mã kiện. Chạy qua quy trình migration hiện có sau khi kiểm tra trên bản sao dữ liệu; lượt đo trong báo cáo chỉ sử dụng schema tổng hợp riêng.

Một bản triển khai đầy đủ có ngân sách pool tối đa `11 × 6 = 66` kết nối. Hai bản tương đương 132, còn 19 trong cấu hình MySQL 151 của máy thử cho các tác vụ khác. Cần tính lại khi tăng replica, thêm worker hoặc đổi pool; các con số này không tự tạo ra khả năng HA.

## Kiểm chứng

Kết quả SQL, HTTP và kiểm tra quyền được lưu tại [query-hardening/evidence](query-hardening/evidence/). Script tái lập: [`verify-query-hardening.py`](../../scripts/verify-query-hardening.py). Bằng chứng trước sửa nằm riêng tại [query-audit](query-audit/), không bị ghi đè.

Thử trên 50.000 vận đơn, 50.000 thanh toán, 10.000 container và 100 tài khoản tổng hợp; MySQL 8.4.13, max_connections=151, buffer pool 128 MiB. Máy 4 vCPU/16 GiB; 6 JVM, mỗi JVM heap 192 MiB, pool 6/min1. Gateway giữ quota IP 12.000/phút và principal 120/phút. Các JAR đo tại commit `3179320`; hash JAR, thời điểm và cấu hình ở `environment.json`.

**31 kiểm tra API/SQL đạt**: tương thích tổng chính xác, trang không COUNT, cursor/offset trả cùng dữ liệu ở vị trí sâu 20.000, mốc thời gian trùng có UUID phân xử, mã cursor sai trả 400, khách khác bị chặn, quyền DB hiện tại và thu hồi session có hiệu lực, liên kết container/soft delete/từ khóa literal giữ đúng. Đã đọc metric runtime: bulkhead 128 cho Identity/Shipment/Payment; khi tắt Kafka không còn thread Admin tại Payment. Các bài SQL hub riêng kiểm tra khóa cùng/khác shipper, tổng toàn phạm vi, quét ngoài trang và quyền.

### SQL đơn lẻ

`EXPLAIN ANALYZE` trên SQL ứng dụng, không phải latency HTTP hoặc p95:

| Truy vấn | Thời gian root node (ms) |
|---|---:|
| Tìm vận đơn, rows | 244 |
| Tìm vận đơn, COUNT | 172 |
| Tìm thanh toán, rows | 120 |
| Tìm thanh toán, COUNT | 72,4 |
| Lấy 21 vận đơn sau cursor sâu | 0,189 |
| Thanh toán theo mã vận đơn chính xác | 0,0729 |

Mẫu tìm vận đơn cũ vượt trần đọc 5 giây trong audit; bản JOIN hiện có plan materialize. Chưa thể suy tốc độ tăng tổng thể từ một mẫu SQL. Tìm thanh toán vẫn quét vùng dữ liệu theo khách hàng; các bộ lọc chính xác không bị ép index này. Identity giảm từ ba xuống hai dạng SELECT user/quyền/session trong mẫu ghi nhận, ngoài tra PK blacklist riêng; không cache quyết định xác thực.

### Burst HTTP đã làm nóng

Mỗi endpoint chờ circuit hồi phục 16 giây, 20 lượt đọc tuần tự làm nóng, nghỉ 5 giây, thêm 3 warmup trước mỗi mức tải. Không restart Gateway giữa endpoint. Mỗi client gửi 5 request liên tiếp, kết nối loopback mới mỗi request, không think time. Dừng tăng tải của endpoint khi tỷ lệ phản hồi không hợp lệ vượt 5%; vì vậy **không đo mức 100**. Trang sâu dùng cursor ở chế độ no-count; chế độ có tổng giữ OFFSET để kiểm tra tương thích. Không chạy build song song.

| Chế độ | Endpoint | Luồng | HTTP 200 / tổng | HTTP 503 | p95 tất cả (ms) | p95 riêng 200 (ms) | 200 hợp lệ/giây |
|---|---|---:|---:|---:|---:|---:|---:|
| Không COUNT | `shipment_page` | 20 | 100/100 | 0 | 4,106.55 | 4,106.55 | 6.73 |
| Không COUNT | `shipment_page` | 50 | 82/250 | 168 | 5,545.96 | 5,837.69 | 7.4 |
| Không COUNT | `payment_search` | 20 | 7/100 | 93 | 5,160.09 | 7,799.08 | 0.48 |
| Không COUNT | `shipment_search` | 20 | 16/100 | 84 | 7,702.16 | 10,302.65 | 1.1 |
| Không COUNT | `shipment_deep_page` | 20 | 100/100 | 0 | 1,986.01 | 1,986.01 | 16.11 |
| Không COUNT | `shipment_deep_page` | 50 | 227/250 | 23 | 4,061.26 | 4,128.41 | 17.47 |
| Có COUNT | `shipment_page` | 20 | 100/100 | 0 | 3,610.78 | 3,610.78 | 9.52 |
| Có COUNT | `shipment_page` | 50 | 56/250 | 194 | 4,977.85 | 5,342.26 | 6.51 |
| Có COUNT | `payment_search` | 20 | 17/100 | 83 | 7,888.97 | 10,323.20 | 1.12 |
| Có COUNT | `shipment_search` | 20 | 9/100 | 91 | 4,003.50 | 7,210.73 | 1.05 |
| Có COUNT | `shipment_deep_page` | 20 | 17/100 | 83 | 6,085.79 | 7,641.28 | 1.53 |

Các lượt này không có HTTP 500, nhưng tỷ lệ 503 và p95 vẫn không đạt tải lớn. p95 của toàn bộ response có thể thấp do từ chối nhanh; phải đọc cùng tỷ lệ thành công và p95 của 200. Chế độ no-count và có COUNT chạy nối tiếp, không có phép random/crossover; không suy chênh lệch thông lượng giữa hai chế độ là tác động riêng của COUNT.

Các lượt cold start/khởi động lại, lượt trước cursor và lượt chẩn đoán Kafka được giữ ở `cold-start/`, `before-keyset/`, `diagnostic-kafka-observation/`. Một số là lượt dừng sớm; không thay chúng bằng kết quả tốt hơn và không trộn vào bảng trên. Phương pháp warmup, pool và admission khác audit gốc, nên chưa có phép A/B cùng điều kiện để tuyên bố tăng capacity.

### Payload hub

Trên cùng hub 1.000 kiện, endpoint mới trả 20 kiện/trang với tổng SQL vẫn bằng 1.000. Ba mẫu không lọc có 30,867–30,867 byte, so với 1,476,700 byte của endpoint legacy trả đủ 1.000 kiện. Đã kiểm tra thêm tìm một kiện và trang tiếp theo; mỗi danh sách có metadata trang riêng. Đây là phép đo payload tuần tự, không phải phép đo thông lượng ghi hub.

`hub-locks.json` chỉ đo mutex dòng hub còn giữ cho giao dải mã. Kiểm tra khóa workflow theo shipper nằm ở integration test MySQL, không dùng probe dòng hub để suy ra throughput mới. Polling giao diện đã đổi từ 12 lên 30 giây; SSE/pending reads được gộp. Không chuyển số byte thành lời hứa băng thông hay số người dùng thực tế.

CI toàn bộ chạy trên head cuối của PR; xem ba job backend/MySQL/Redis, frontend và cài mới 13 JVM. Các lượt local có test opt-in chưa bật phải được đọc là skipped, không tính thành pass. CI bật các biến MySQL/Redis tương ứng. Run [49101097647](https://github.com/munonguyen/Green-Supply-Chain-Smart-Logistics-Tracker-CCADRO-/actions/runs/49101097647) phát hiện pool starvation ở RowMapper Chat sau khi giảm thời gian chờ kết nối: một request gửi trùng trả 503. Đã sửa đường đọc lồng nhau và tăng sức kiểm tra bằng pool hai kết nối; không đánh dấu lượt CI thất bại này là đạt. Xem `ci-chat-pool-regression.json` và CI trên commit sửa sau cùng.


## Giới hạn còn lại

LIKE có wildcard đầu chuỗi vẫn phải quét dữ liệu trong phạm vi tìm kiếm; index B-tree không biến nó thành truy vấn text có chi phí cố định. Tìm chuỗi ngắn, từ khóa rất phổ biến, nhiều từ khóa hoặc offset sâu của API tương thích cần đo tiếp với phân bố dữ liệu thực. Nếu cần tìm kiếm lớn hơn, hãy chọn yêu cầu tìm kiếm rõ ràng rồi mới đánh giá MySQL FULLTEXT hoặc Elasticsearch; không thêm hạ tầng chỉ vì tên helper cũ có chữ Elastic.

API workspace cũ vẫn có thể trả toàn bộ dữ liệu nếu client cũ chủ động gọi. Frontend live đã chuyển sang API có giới hạn. Không dùng endpoint cũ cho màn hình tải lớn.

Hệ thống vẫn dùng chung schema MySQL; SSE và chat còn có phần trạng thái trong bộ nhớ tiến trình. Danh sách tóm tắt Chat vẫn đọc latest/unread theo từng phòng (danh sách tối đa 200); chưa đo tải Chat dày đặc. Các sửa đổi này không chứng minh triển khai nhiều replica là HA. Phép thử loopback không bao gồm độ trễ Internet, GPS thật, tải Kafka, thanh toán/email thật hoặc fan-out SSE lớn. Không suy ra số người dùng vận hành hoặc độ chính xác CO₂e từ bài đo này.

## Tái lập trên máy thử riêng

Cần MySQL 8.4/Redis thử, Python dependencies trong `scripts/workflow-test-requirements.txt`, các cổng 18000–18004, 18020, 18888 và 19888 trống. Đặt `E2E_MYSQL_CONTAINER` và `E2E_MYSQL_ROOT_PASSWORD` cho container thử được quyền tạo schema. Không dùng DB vận hành. Harness giữ token/mật khẩu trong `/tmp/verdant-query-audit`, không đưa vào bằng chứng đã commit. Mỗi lần `start` tạo schema mới; `stop` chỉ dừng process sở hữu và giữ DB để xem lại. Không chạy build hoặc bài đo khác song song với load.

```bash
mvn -f backend/pom.xml -pl identity-service,asset-service,shipment-service,payment-service,hub-shipper-service,api-gateway -am -DskipTests package
python scripts/verify-query-hardening.py start
python scripts/verify-query-hardening.py seed
python scripts/verify-query-hardening.py plans
python scripts/verify-query-hardening.py correctness
python scripts/verify-query-hardening.py load --steady
python scripts/verify-query-hardening.py load --steady --exact
python scripts/verify-query-hardening.py hub
python scripts/verify-query-hardening.py stop
```

`load` không có `--steady` khởi động lại Gateway trước từng endpoint để chẩn đoán cold start; phải ghi nhận riêng, không trộn vào bảng steady-state. Bộ đếm statement gồm warmup lẫn request đo. Bài hub seeding chạy một lần trong mỗi schema mới. So sánh capacity trước/sau cần chạy cả hai phiên bản trên máy và phương pháp làm nóng giống nhau; dữ liệu hiện tại chưa đáp ứng điều kiện đó.
