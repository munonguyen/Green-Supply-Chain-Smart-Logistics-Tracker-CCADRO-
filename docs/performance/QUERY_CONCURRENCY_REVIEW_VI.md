# Rà soát tìm kiếm, query và tải đồng thời — 13/12/2026

**Kết luận: chưa tối ưu hoàn toàn và chưa đủ cơ sở coi kiến trúc hiện tại là vững cho tải lớn.** MVP có phân trang, ràng buộc dữ liệu, transaction, kiểm tra quyền và lớp bảo vệ Gateway. Tuy nhiên đã tái hiện query tìm vận đơn chậm nghiêm trọng, trả HTTP 500 khi chạm giới hạn đồng thời và phản hồi hub chưa được giới hạn kích thước. Test chức năng đạt trước đó không chứng minh khả năng chịu tải.

Phạm vi nguồn: commit `3410e85ea7785fd951bc4123550c53c2296f020b`, nhánh ứng dụng PR #7. Đợt này **chỉ thêm harness/bằng chứng/tài liệu audit**, không sửa query, quota hoặc cấu hình bảo vệ trong mã ứng dụng. SQL ứng viên bên dưới chưa được áp dụng.

## 1. Có Elasticsearch thật không?

**Chưa có.** Không thấy Elasticsearch/OpenSearch service trong Compose, client trong các POM hoặc index Elasticsearch được quản lý bởi ứng dụng. Có hai đường tìm kiếm:

- [ElasticSearchSupport](../../backend/asset-service/src/main/java/com/ccadro/asset/service/ElasticSearchSupport.java): fuzzy/weighted search trong bộ nhớ Java, sau khi service đã lấy dữ liệu. Ví dụ [VehicleService](../../backend/asset-service/src/main/java/com/ccadro/asset/service/VehicleService.java#L38) gọi `findAll()` rồi lọc/xếp hạng.
- API `/page` dùng MySQL. [JpaPages](../../backend/pagination-core/src/main/java/com/ccadro/pagination/JpaPages.java#L86) tìm trên generated `search_document` bằng `LIKE '%token%'`; [tìm vận đơn](../../backend/shipment-service/src/main/java/com/ccadro/shipment/controller/PagedListController.java#L55) còn xét container liên kết.

Trong schema thử hiện hành không có FULLTEXT index. Có nhiều B-tree index tốt cho owner/trạng thái/thời gian/phân trang; chúng không biến tìm substring trên LONGTEXT thành tra cứu từ khóa hiệu quả. API phân trang cũng không tự có cùng fuzzy/ranking semantics với helper trong bộ nhớ.

Tài liệu [pagination.md](pagination.md) ghi số đo PostgreSQL và GIN/trigram trước chuyển MySQL; đã đánh dấu là lịch sử, không dùng làm bằng chứng hiệu năng bản hiện tại.

## 2. Đã thử như thế nào?

- MySQL **8.4.13**, schema tổng hợp riêng: **50.000 vận đơn, 50.000 thanh toán, 10.000 container**, hai chủ dữ liệu, **100 tài khoản thật có JWT**.
- Tài nguyên: cgroup **4 vCPU**, **16 GiB RAM**; 6 JVM: Gateway, Identity, Asset, Shipment, Payment, Hub. Mỗi JVM `-Xmx192m`, `ActiveProcessorCount=2`; 5 pool SQL đặt 10 connection/pool, khớp mức maximum mặc định Hikari thông dụng của bản này. Minimum idle cũng 10.
- MySQL được đo có `max_connections=151`, InnoDB buffer pool **128 MiB**. Đây là cấu hình phát triển nhỏ, không đại diện server production đã tuning.
- Đọc HTTP qua Gateway, Identity và MySQL thật; kiểm tra kích thước trang và chủ dữ liệu. Client kết nối loopback, **mở connection HTTP mới mỗi request**, không TLS, không thời gian người dùng suy nghĩ. Mỗi client gửi liên tiếp 5 request, 3 request warmup mỗi mức 20/50/100.
- Đây là **burst test ngắn với 20–100 client gửi request**, không phải chứng nhận số người dùng, bài tải dài hoặc SLO. Chưa đo GPS/Kafka/chat/ghi nghiệp vụ đồng thời, trình duyệt/WAN hoặc failover nhiều node.
- Có hai chế độ: giữ quota mặc định; sau đó chỉ nâng quota **peer/IP của Gateway thử** lên 100.000/phút để quan sát backend. JWT/quyền/quota principal 120/phút được giữ. Không đổi cấu hình hệ thống người dùng hay gửi tới provider thật.

[Metadata](query-audit/environment.json), [kiểm tra dataset/index](query-audit/dataset-check.json), [query plans](query-audit/sql-plans.json) và các JSON phía dưới là nguồn số liệu. Không đưa token, mật khẩu hoặc hồ sơ thật vào report.

## 3. Kết quả HTTP

### Giữ policy mặc định

Chuỗi tải đọc trang vận đơn dùng nhiều JWT nhưng chung IP loopback. Mức 20: **100/100 HTTP 200**, p95 **1.048 ms**. Sang mức 50 trong cùng cửa sổ quota: **194/250 HTTP 200**, **56 HTTP 429**. Đây là quota, không phải 56 query DB thất bại.

[IngressProtectionFilter](../../backend/api-gateway/src/main/java/com/ccadro/gateway/configuration/IngressProtectionFilter.java#L66) áp `edge-peer` theo IP cho cả các API thông thường, mặc định **300 request/phút**. Nhiều nhân viên chung NAT/VPN sẽ cùng chia bucket này. Ví dụ 100 màn hình hub poll 12 giây/lần đã tạo khoảng 500 request/phút, chưa tính click, tìm kiếm hay các màn hình khác. Cần định mức peer quota và principal quota theo mô hình truy cập; không tắt bảo vệ chỉ để đạt benchmark.

[Bằng chứng mặc định](query-audit/http-load-default-policy.json). Các mức này chạy nối tiếp; không diễn giải 56 lỗi thành kết luận một burst 250 request riêng biệt chắc chắn bị giới hạn.

### Chỉ nâng peer quota trong môi trường thử

| Luồng | Client đồng thời | HTTP 200 / tổng | HTTP 500 | HTTP 503 | p95 tất cả phản hồi | Throughput HTTP 200 hợp lệ |
|---|---:|---:|---:|---:|---:|---:|
| Trang đầu vận đơn | 20 | 100/100 | 0 | 0 | 737 ms | 31,74 req/s |
| Trang đầu vận đơn | 50 | 249/250 | 1 | 0 | 1.337 ms | 47,19 req/s |
| Trang đầu vận đơn | 100 | 114/500 | 23 | 363 | 1.683 ms | 22,14 req/s |
| Tìm thanh toán bằng keyword | 20 | 100/100 | 0 | 0 | 3.378 ms | 7,53 req/s |
| Tìm thanh toán bằng keyword | 50 | 25/250 | 10 | 215 | 2.770 ms | 5,23 req/s |

**p95 có cả lỗi trả nhanh**, nên không dùng một p95 thấp hơn để nói hệ thống chạy tốt hơn. Lượt 100 của tìm thanh toán được dừng sau mức 50 lỗi nhiều. Không khuếch đại query tìm vận đơn đã quá chậm thành 20–100 scan cùng lúc. Không có kết quả tải cho một nhánh nghĩa là chưa đo, không phải đạt.

Chuỗi đầu còn ghi nhận warmup 503 ở các kịch bản tiếp theo sau burst 100; không coi các nhánh đó là đã đo độc lập. Sau đó Gateway thử được khởi động lại để đo riêng luồng thanh toán, giữ nguyên backend và DB.

[Bằng chứng chuỗi đầu](query-audit/http-load-diagnostic.json), [thanh toán độc lập](query-audit/http-load-diagnostic-payment_search.json).

### Vì sao xuất hiện 500/503?

Actuator xác nhận bulkhead **25 concurrent calls cho mỗi tên** `identity-introspection` và `payment-service` trong lượt đo. Log ghi nhận `io.github.resilience4j.bulkhead.BulkheadFullException` thành HTTP 500. Sau burst, circuit breaker từ chối nhiều request với 503; hiệu ứng còn kéo sang request sau burst.

[Metrics có tag](query-audit/gateway-bulkhead-by-name.json), [log lỗi đã lọc](query-audit/gateway-overload-errors.json). [UpstreamErrorHandler](../../backend/api-gateway/src/main/java/com/ccadro/gateway/configuration/UpstreamErrorHandler.java) xử lý timeout/circuit-open nhưng chưa xử lý BulkheadFullException. Đây là lỗi ứng xử khi quá tải, không phải bằng chứng DB hỏng. Không chỉ tăng bulkhead lên 100: phải tính cả connection pool, hàng đợi, deadline và khả năng xử lý của upstream, rồi trả 503/Retry-After phù hợp khi hết chỗ.

## 4. Query chậm nằm ở đâu?

### P1 — IN/UNION trong tìm vận đơn bị thực thi phụ thuộc theo từng dòng

Query hiện hành:

```sql
... WHERE s.customer_id = :owner
AND s.id IN (
  SELECT id FROM shipment WHERE search_document LIKE :term
  UNION SELECT assigned_shipment_id FROM container ...
  UNION SELECT linked.id FROM shipment linked JOIN container c ...
)
```

MySQL plan thể hiện `in_optimizer`/dependent union; nhánh container được đọc lặp cho nhiều dòng vận đơn. Trong plan bị giới hạn, một nhánh đã lặp hơn 100 lần và đọc gần 10.000 container mỗi vòng mà chưa xong. Kiểm tra **SELECT thật**, đặt `max_execution_time=5000` chỉ cho connection profiler, xác nhận cả query lấy dòng và query count đều bị **MySQL 3024 sau khoảng 5.005 ms**. Trước khi đặt cap, có lượt profiler chạy quá 39 giây và được dừng thủ công.

Chỉ `EXPLAIN ANALYZE` có thể trả plan đã bị ngắt thay vì ném 3024; harness đã bổ sung xác nhận bằng SELECT thật cho trường hợp chạm cap. Không ghi plan bị ngắt như query đã hoàn tất.

Một ứng viên đổi sang **JOIN derived UNION đã materialize** giữ tập ID trùng được loại bỏ, ownership và điều kiện liên kết cũ. Trên dataset này: query rows khoảng **143 ms**, count khoảng **143 ms**. Đã kiểm tra **8 case SQL** về owner, liên kết ID, fallback bằng code, ưu tiên ID, soft-delete, nhiều token và wildcard literal: kết quả bằng query cũ và bằng tập kỳ vọng.

Đây là so sánh plan/SQL một lượt, **chưa phải ứng dụng sau tối ưu**, không khẳng định một hệ số tăng tốc cố định hay mọi cardinality đều dùng cùng plan. [SQL ứng viên](query-audit/shipment-search-candidate.sql), [8 kiểm tra](query-audit/candidate-contract.json). Cần kiểm thử endpoint/đồng thời và `EXPLAIN` với phân bố dữ liệu khác trước khi thay mã.

### P1 — LIKE và COUNT vẫn xử lý nhiều dòng dù response ít dòng

- Payment search vẫn lọc substring sau khi đọc nhiều bản ghi; có index được dùng không đồng nghĩa đọc ít dòng.
- Delta statement của lượt thanh toán: query rows và query count, mỗi loại **131 lần**, mỗi loại xét **6.338.697 lượt dòng**; dữ liệu rows trả ra chỉ **69 dòng**. Thời gian DB cộng dồn khoảng 91.413 ms + 61.068 ms trên nhiều connection, **không phải latency của một request**.
- Trang đầu vận đơn: data query chỉ xét khoảng 39,5 dòng/lần, nhưng count xét khoảng 24.245 dòng/lần. Count có thể đắt hơn phần lấy 20 dòng rất nhiều.
- Trang sâu offset 20.000 vẫn cần đi qua phần dữ liệu bị bỏ; plan thử khoảng 179 ms, trong khi trang đầu khoảng 1,7 ms. Hai số là sample SQL đơn lẻ, không phải p95.
- Tra cứu prefix trên `transaction_code` có range/index path và sample khoảng 1,2 ms; đây là **nghiệp vụ tìm mã khác substring đa trường**, không được thay âm thầm mọi tìm kiếm bằng prefix.

[Delta vận đơn](query-audit/statement-deltas-diagnostic.json), [delta thanh toán](query-audit/statement-deltas-diagnostic-payment_search.json). Hướng sửa: ưu tiên exact/prefix cho mã, thu hẹp owner/status/time trước, cân nhắc `hasNext`/cursor cho danh sách không cần tổng chính xác, cache summary với quy tắc hết hạn rõ ràng. FULLTEXT/Elasticsearch cần thiết kế semantics riêng cho tiếng Việt, mã ngắn, substring và typo; không phải thay `LIKE` là giữ nguyên hành vi.

### P1 — Endpoint cũ / hub chưa bounded ở DB

Các endpoint compatibility có `findAll`/list toàn hub rồi filterAndRank trong Java; `/page` tốt không bảo vệ được những endpoint này. Một query q nhỏ cũng có thể cần đọc hết hub trước khi lọc.

Probe thật qua Gateway: 1.000 kiện hub trả **1.476.700 byte** (~1,48 MB), 3 sample khoảng 2.122/349/439 ms; q chỉ khớp 1 kiện trả 2.176 byte nhưng vẫn đi qua cách tải/lọc toàn hub của service. UI [poll 12 giây](../../frontend/src/systems/hub/features/portal/ShipperPortalPage.jsx#L1245), đồng thời nhận sự kiện SSE để refresh. Riêng 100 client ở mức dữ liệu này có thể tạo khoảng **12,3 MB/s payload chưa nén** nếu mỗi client tải toàn response 12 giây/lần; đây là phép tính, không phải đo network thực tế.

[Payload probe](query-audit/hub-workspace.json). Cần phân trang/filter tại SQL, tách số tổng/chi tiết, tải phần thay đổi và gộp refresh; cân nhắc giảm polling khi SSE hoạt động, tab ẩn hoặc request trước chưa xong. Không cắt response legacy âm thầm vì có thể làm sai nghiệp vụ hiện có.

### P1/P2 — Khóa toàn hub bảo vệ đúng số dư nhưng giới hạn ghi song song

[HubWorkflowLock](../../backend/hub-shipper-service/src/main/java/com/ccadro/hubshipper/service/HubWorkflowLock.java#L16) khóa một row hub cho thao tác shipper/item. Probe InnoDB thật: cố ý giữ khóa 300 ms, request khóa cùng hub đợi **283 ms**, hub khác **1,27 ms**. Nó chứng minh phạm vi chặn, không phải benchmark throughput POD/COD thực tế.

[Lock probe](query-audit/hub-locks.json). Cần giữ các bảo đảm chống cộng tiền trùng; nếu tăng tải, đo critical section rồi chuyển dần sang khóa shipper/item theo thứ tự nhất quán, giảm đọc cả hub bên trong transaction. Không bỏ lock hoặc chỉ thêm thread để giải quyết vấn đề này.

## 5. Kiến trúc có nền tảng gì và còn thiếu gì?

| Đã có nền tảng hữu ích | Giới hạn hiện tại |
|---|---|
| Gateway xác thực, quotas, timeout, circuit breaker, metrics | Quota theo peer có thể gộp người dùng cùng NAT; bulkhead thiếu cấu hình rõ và mapping quá tải; spike có thể mở breaker |
| SQL phân trang, bound params, stable order, index owner/time, ownership trên server | Leading wildcard, dependent union, COUNT lặp, trang sâu, list/hub cũ tải nhiều dữ liệu |
| Transaction, unique/idempotency, khóa chống trùng COD/POD | Row khóa hub rộng; đọc lớn kéo dài critical section; chưa đo write-heavy/GPS cùng tải đọc |
| Redis/Kafka và service tách biệt | Redis không tự cache mọi query; Gateway vẫn gọi Identity mỗi request. Kafka không làm truy vấn đọc hiện hành nhanh hơn |
| MySQL đơn giản cho intern | Chung MySQL là chung điểm nghẽn và miền lỗi; chưa có bằng chứng HA/failover DB hoặc tải đa node |
| Frontend debounce 300 ms và bỏ response cũ ở paged lists | Hủy fetch không chứng minh query server đã bị hủy; hub còn polling/SSE refresh cả khối |

```mermaid
flowchart LR
  U[Nhiều client] --> G[Gateway: quota + bulkhead]
  G --> I[Identity mỗi request]
  I --> M[(MySQL chung)]
  G --> D[Shipment / Payment / Hub]
  D --> M
  G --> R[(Redis quota / blacklist)]
```

**Connection budget:** đa số service chưa định nghĩa maximum/minimum/connection timeout riêng; Chat đặt maximum 5. Nếu 10 service SQL còn lại dùng maximum Hikari mặc định 10 thì một bộ service có trần **105 connection**; hai bộ là **210**, lớn hơn `max_connections=151` của MySQL thử. Đây là phép dự toán theo default, không phải số connection thực tế của mọi deployment. Cần ngân sách connection theo replica và chừa phần vận hành; không đơn giản tăng tất cả pool. Chưa thấy deadline SQL đọc được đặt thống nhất cùng deadline HTTP/client trong cấu hình hiện hành.

SSE/subscriber map và Chat fan-out cũng cần rà khi chạy nhiều instance. Chỉ clone thêm JVM chưa chứng minh realtime đa node đúng hoặc DB đủ sức. Giữ microservices theo đề bài là được; chưa cần thêm database-per-service hoặc Elasticsearch chỉ để tăng số công nghệ.

## 6. Thứ tự cải thiện phù hợp intern

1. **P0/P1:** áp dụng và kiểm chứng rewrite query tìm vận đơn; xử lý BulkheadFullException như quá tải có kiểm soát; định nghĩa quota IP/principal và bulkhead rõ ràng. Xác minh không bỏ quyền/revocation để tăng tốc.
2. **P1:** đưa các màn hình hay dùng về query bounded; phân trang hub và filter owner/shipper trong SQL; giảm COUNT/poll/response thừa; thêm keyset cho lịch sử/trang sâu khi cần.
3. **P1:** lập connection/timeout budget; theo dõi active/pending pool, p95, error rate, rows examined, slow query và heap. Tuning buffer pool theo dataset/RAM. Chạy lại cùng dữ liệu trước/sau.
4. **P2:** chỉ bổ sung FULLTEXT/Elasticsearch khi đã chốt yêu cầu typo/ranking/substring và dữ liệu/tải vượt khả năng phương án MySQL đã tối ưu; phải có đồng bộ index, replay và kiểm tra quyền.
5. Nghiệm thu bằng mô hình người dùng thực: số phiên, thao tác/phút, tỷ lệ đọc/ghi, GPS, số hub và phân bố dữ liệu; chạy ổn định dài hơn, thử phục hồi khi lỗi. Chưa đưa ra con số “hỗ trợ N người dùng” từ burst test này.

## 7. Tái lập

Cần MySQL/Redis thử, các JAR hiện hành, Python dependencies trong `scripts/workflow-test-requirements.txt`. Harness chỉ dùng loopback, schema mới và log/token private dưới `/tmp/verdant-query-audit`; không dùng DB vận hành. `E2E_MYSQL_CONTAINER` và `E2E_MYSQL_ROOT_PASSWORD` phải trỏ vào MySQL thử được cấp quyền tạo schema, tuyệt đối không in secret. Các cổng 18000–18004, 18020, 18888, 19888 phải trống; không giết process khác để chiếm cổng.

```bash
mvn -f backend/pom.xml -pl identity-service,asset-service,shipment-service,payment-service,hub-shipper-service,api-gateway -am -DskipTests package
python scripts/audit-query-concurrency.py start
python scripts/audit-query-concurrency.py seed --rows 50000
python scripts/audit-query-concurrency.py plans
# Lượt default-policy cần ghi nhận riêng trước khi nâng quota thử.
python scripts/audit-query-concurrency.py load
python scripts/audit-query-concurrency.py diagnostic-gateway
python scripts/audit-query-concurrency.py load
# Reset Gateway trước workload độc lập để tách ảnh hưởng breaker của lượt trước.
python scripts/audit-query-concurrency.py diagnostic-gateway
QUERY_AUDIT_SCENARIO=payment_search python scripts/audit-query-concurrency.py load
python scripts/verify-search-query-candidate.py
python scripts/audit-query-concurrency.py diagnostic-gateway
python scripts/audit-query-concurrency.py hub
python scripts/audit-query-concurrency.py stop
```

Stop chỉ dừng JVM/road fixture do harness sở hữu, giữ container và schema tổng hợp để điều tra. Không xóa hay reset dữ liệu khác. Các file JSON là lần đo cụ thể, số lần chạy sau sẽ khác. Không trộn dữ liệu gốc PostgreSQL với kết quả MySQL mới.
