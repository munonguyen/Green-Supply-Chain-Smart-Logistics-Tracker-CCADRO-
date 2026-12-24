# Log tập trung cho Verdant

Luồng: JSON ECS file → Filebeat → ingest pipeline → Elasticsearch data stream →
Kibana. Đây là stack bật riêng, không index dữ liệu entity hay thay MySQL. Metrics
và traces tiếp tục dùng Prometheus/Tempo. Xem [kế hoạch](../../docs/ELASTIC_LOGGING_PLAN_VI.md).

## Chạy local hoặc máy chủ riêng

### Mac có Docker Desktop

Mở Docker Desktop, chờ engine chạy; cài Python 3.10+. Trong Docker Desktop →
Settings → Resources, cấp ít nhất 4 GiB RAM cho riêng log stack (ứng dụng cần thêm
tài nguyên) và đảm bảo disk image của Docker còn dung lượng. Preflight kiểm tra
đĩa chứa checkout; không đo được dung lượng còn lại bên trong disk image Docker Desktop.
Giữ project trong thư mục local được Docker Desktop cho phép chia sẻ, tránh iCloud Drive.

Từ thư mục gốc checkout đúng nhánh `feat/elastic-centralized-logging`, chạy:

```bash
bash START_VERDANT_LOGS_MAC.command
```

Launcher kiểm tra Docker Desktop local, RAM của VM, Compose 2.33.1+, Intel/Apple
Silicon native, rồi chạy cùng `manage.py start` và mở `http://localhost:15601`.
Không cần Rosetta hay `--platform linux/amd64` trên Apple Silicon; cả ba image
8.19.25 có manifest `linux/arm64` và `linux/amd64`. Không chạy launcher bằng sudo.
Không tự đổi context; nếu đang chọn daemon remote, chọn context Docker Desktop
trong giao diện Docker rồi chạy lại. Mật khẩu không in ra terminal:

```bash
pbcopy < .local/elastic/kibana_user_password
```

Đăng nhập user `verdant_log_reader`, dán mật khẩu; xóa clipboard sau khi dùng.
Launcher chỉ bật hạ tầng log. Discover chưa có log ứng dụng là bình thường nếu
chưa bật encoder/mount cho các service như mục bên dưới. Script không khởi động
toàn bộ ứng dụng, chuyển dữ liệu Cloud hay public Kibana lên Internet.

Nghiệm thu trên Mac sau khi đã tạo fixture bằng Maven/Java 17:

```bash
mvn -B -f backend/observability-core/pom.xml test
python3 infra/elastic/smoke.py --with-kibana --evidence .local/elastic/mac-smoke-results.json
python3 infra/elastic/reapply_smoke.py
```

Smoke sẽ tạm dừng Elasticsearch và restart Filebeat để thử phục hồi; chạy trước
khi thu log thật. Kết quả CI Linux không thay thế nghiệm thu Docker Desktop trên
máy bạn. Dừng stack bằng `python3 infra/elastic/manage.py stop`; state được giữ lại.

### Lệnh chung

Cần Docker Compose 2.33.1+, Python 3.10+, tối thiểu khoảng 4 GB RAM trống và **8 GB đĩa
trống** cho ba image, dữ liệu và queue. Version cố định 8.19.25 cho cả ba thành
phần; kiểm tra bản vá/image scan trước triển khai thực. Stack một node không HA.

```bash
python3 infra/elastic/manage.py init
python3 infra/elastic/manage.py preflight
python3 infra/elastic/manage.py start
python3 infra/elastic/manage.py status
```

`init` tạo `.local/elastic` (700), secret files (600), registry, queue và dữ liệu
riêng; không in mật khẩu. Không commit hoặc gửi thư mục này. `preflight` chỉ đọc,
chặn Docker VFS và thiếu đĩa trước khi pull image. Với đủ image cache cần tối thiểu
2 GiB trống để khởi động, lần pull đầu cần 8 GiB; đây không phải sizing lưu trữ
cho toàn bộ 7 ngày. `start` provision Elasticsearch, chạy Filebeat/Kibana, chờ
Kibana available và tự tạo data view `verdant-logs`. Lặp lại không xóa data stream
và không tạo thêm API key/token nếu các secret còn nguyên.

Cloud hiện tại đã được thử thực tế: Docker VFS không đủ đĩa cho image/container;
kernel còn thiếu `/proc/self/coredump_filter` mà Elasticsearch 8.19.25 yêu cầu,
cả trong runtime trực tiếp và container đã kiểm tra. Máy này không phù hợp để
giữ stack chạy. Dùng máy Linux/Docker Desktop được hỗ trợ, không sửa JAR hoặc
tắt bootstrap/security checks để ép chạy trên kernel thiếu chức năng đó.

Kibana: `http://localhost:15601`, user `verdant_log_reader`; mật khẩu trong
`.local/elastic/kibana_user_password`. User đọc được log và quản lý saved objects
của Kibana; không được ghi log hoặc quản trị Elasticsearch. Không dùng tài khoản
`elastic` trong Filebeat hoặc Kibana. `elastic` chỉ dùng bootstrap/quản trị.
API key của Filebeat có monitor và create_doc/auto_configure chỉ cho đúng stream;
không có quyền đọc, đổi template hoặc ILM. Filebeat gửi thao tác create cho data stream.
Kibana service account phục vụ nội bộ Kibana, khác user đăng nhập ở trên.

Từ máy khác dùng SSH tunnel, ví dụ `ssh -L 15601:127.0.0.1:15601 user@server`.
Không mở firewall, reverse-proxy hoặc domain public cho 19200/15601. HTTP nội bộ
được giới hạn ở Docker network riêng/loopback; môi trường nhiều host hoặc mạng
không tin cậy phải thêm TLS và quản lý secret phù hợp trước khi sử dụng.
Filebeat chỉ nối network internal; Elasticsearch/Kibana có thêm bridge quản trị
với gateway priority rõ ràng để publish loopback hoạt động trên Docker mới.

## Bật file ECS cho service

Sau khi **build lại các JAR/image** có encoder mới, cấu hình:

```text
LOGGING_CONFIG=classpath:com/ccadro/observability/logback-elastic.xml
VERDANT_ECS_LOG_DIRECTORY=/đường/dẫn/tới/.local/elastic/logs
```

Console giữ format cũ để rollback, còn file dùng ECS. Để bật trên bộ Docker domain,
merge `infra/elastic/domain-logs.override.yaml` sau compose domain hiện có và truyền
thêm `--env-file /đường/dẫn/tới/.local/elastic/compose.env` (giữ các env-file release
đã có). Chạy `manage.py start` trước để chuẩn bị quyền thư mục log: owner 10001,
group của người chạy, mode 2770. Override bổ sung bind mount, không thay volume DB.
Chạy `docker compose ... config` để kiểm tra model hợp nhất trước khi restart.

Override bật tạo/propagate trace context nhưng tắt export OTLP để không gửi sang
collector chưa được triển khai. Muốn xem span trong Tempo phải cấu hình exporter
và endpoint thực riêng. Log chỉ có trace/span khi request hoặc tác vụ có context;
không tự bịa trace cho startup/background log.

Không chạy collector Loki/Alloy đọc cùng thư mục ECS này. Stack cũ vẫn độc lập;
rollback bằng cách bỏ override/LOGGING_CONFIG, restart service và `manage.py stop`.
Lệnh stop không xóa thư mục dữ liệu. Xóa state khi vẫn còn ES data sẽ làm mất
credential bootstrap; sao lưu dữ liệu và secrets cùng nhau theo chính sách riêng.

## Discover và phân tích

`start` tự tạo data view `logs-verdant.app-*`, time field `@timestamp` với ID
`verdant-logs`. Nếu khởi động stack bằng Compose thủ công, có thể tạo view này
trong Kibana. Chọn đúng khoảng thời gian. Các query KQL:

```text
service.name : "payment-service" and log.level : "error"
http.response.status_code >= 500
trace.id : "<trace-id-từ-X-Trace-Id>"
event.action : "http.request" and event.duration >= 2000000000
event.outcome : "ROLLED_BACK"
```

`event.duration` là nanosecond. Log generic có thể không có HTTP/event fields;
exception message thô không được đưa vào error object. Business logger hiện có
vẫn có message đã che dữ liệu; không suy diễn mọi message đã có structured action.
Log lưu ở đây là quan sát vận hành, không phải sổ đối soát thanh toán/CO₂.

## Giới hạn, lưu trữ và vận hành

- 1 primary, 0 replica do chỉ một node; không có failover.
- ILM rollover 1 ngày hoặc primary 1 GB, delete sau 7 ngày tính từ lifecycle của
  backing index. Không đảm bảo từng document bị xóa đúng phút thứ 7 ngày.
- File xoay 8 MB, tối đa 64 MB/service và 2 ngày; giới hạn size là lịch sử đã xoay,
  còn file hiện hành/độ trễ cleanup có thể khiến dung lượng vượt mức này tạm thời.
- Filebeat có registry và disk queue 256 MB; queue đầy tạo backpressure. Nếu log
  bị xóa/rotate quá tuổi trước khi đọc, vẫn có thể mất log. Không hứa exactly-once:
  sự cố tại ranh giới ACK/registry có thể phát lại event.
- Log JSON sai/thiếu envelope bị drop ở Filebeat; service ngoài allowlist hoặc
  timestamp sai bị drop ở pipeline. Field ngoài mapping strict không được index;
  theo dõi log shipper để nhận lỗi publish. Không lưu raw/error index chứa payload.
- Chỉ các trường được encoder cho phép được ghi. Regex che dữ liệu là lớp phòng vệ,
  không bảo đảm nhận diện mọi PII trong văn bản tự do: không log body, PDF, SQL
  bind values, token, cookie hoặc message Kafka. Message quá dài bị bỏ toàn bộ.
- Theo dõi disk, trạng thái Filebeat, lỗi publish và age của sự kiện gần nhất. Cảnh
  báo độ trễ/API lỗi tiếp tục dùng Prometheus hiện có; cần destination nhận cảnh
  báo thật trước khi gọi là trực vận hành hoàn chỉnh.

## Kiểm tra

```bash
python3 -m unittest discover -s infra/elastic -p 'test_*.py'
python3 infra/elastic/smoke.py                 # Elasticsearch + Filebeat đang chạy
python3 infra/elastic/smoke.py --with-kibana   # thêm kiểm tra Kibana và data view
```

Smoke chỉ gửi log tổng hợp, kiểm tra mapping/retention/quyền, tìm trace và restart
shipper; không gọi SMS, mail hay thanh toán. Bằng chứng CI lưu dưới artifact riêng.
Các index chứa dữ liệu thật vẫn phải có quyền truy cập/retention và backup riêng.

Nguồn: [Elastic 8.19.25](https://www.elastic.co/blog/elastic-stack-8-19-25-released),
[Filebeat ingest pipeline](https://www.elastic.co/docs/reference/beats/filebeat/configuring-ingest-node),
[filestream](https://www.elastic.co/docs/reference/beats/filebeat/filebeat-input-filestream).
