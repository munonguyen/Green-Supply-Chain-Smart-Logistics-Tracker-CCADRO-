# Kế hoạch và phạm vi log tập trung

Phạm vi: log kỹ thuật của 11 service và API Gateway. Dữ liệu nghiệp vụ, quyết
định phân quyền, thanh toán và sổ CO₂ tiếp tục dùng service/MySQL. Không đồng bộ
entity, chứng từ hoặc payload Kafka vào Elasticsearch.

## Các bước triển khai

1. Giữ console JSON tương thích Loki; thêm encoder ECS và file xoay vòng bật riêng.
   Chỉ nhận các thuộc tính cấu trúc được cho phép; che credential, email và các
   trường định danh nhạy cảm trước khi ghi file. Access log dùng route template.
2. Thêm stack tùy chọn: Filebeat → ingest pipeline → Elasticsearch → Kibana.
   Pipeline kiểm tra schema và service, loại sự kiện không hợp lệ. Filebeat có
   registry/queue bền vững; không mount Docker socket hoặc toàn bộ log của host.
3. Bootstrap template, lifecycle 7 ngày, data stream, tài khoản shipper chỉ ghi
   và tài khoản Kibana riêng. HTTP chỉ nằm trong mạng Docker riêng và loopback;
   truy cập từ xa qua SSH tunnel, không gắn Kibana vào domain công khai.
4. Kiểm thử encoder, access log, cấu hình, pipeline, sự kiện bị loại, quyền đọc/ghi,
   lưu rồi tìm theo trace ID, và khởi động lại shipper. Ghi rõ kiểm tra nào đã chạy.

## Quy mô MVP

- Một Elasticsearch node: 1 primary shard, 0 replica vì chỉ có một node; **không HA**.
- Chưa thêm Kafka/Logstash/sharding theo tenant. Retry và queue đủ cho bài thực tập;
  queue đầy tạo backpressure, log cục bộ vẫn có thể hết hạn trước khi được gửi.
- File mỗi service tối đa 64 MB, xoay theo ngày/kích thước, giữ tối đa 2 ngày.
  Elasticsearch xóa theo ILM sau rollover; 7 ngày là chính sách, không phải hạn xóa
  tuyệt đối từng document. Thao tác bootstrap không được xóa lịch sử đang có.
- Dùng phiên bản cố định cùng dòng cho Elasticsearch, Kibana, Filebeat. Kiểm tra
  bản vá và tài nguyên trên máy triển khai trước khi mở rộng ra production.

## Thu thập và phân tích

| Loại | Dữ liệu | Phân tích |
|---|---|---|
| Access | service, method, route template, status, duration, trace/span | API lỗi, request chậm, xuyên service |
| Exception | error type, giới hạn stack frames; không lấy exception message thô | Nhóm nguyên nhân lỗi |
| Business event | action/outcome, thời gian; chỉ field trong allowlist | Điều tra thao tác thất bại |
| Kafka | log lỗi do ứng dụng phát; không copy message payload | Retry/lỗi xử lý; lag tiếp tục lấy từ metrics |

Prometheus/Tempo giữ vai trò metrics/traces. Loki vẫn là cấu hình cũ để rollback;
không bật đồng thời hai collector cho cùng bộ file trong vận hành bình thường.
Không dùng log thay sổ kiểm toán tài chính hoặc chứng cứ pháp lý.

## Nghiệm thu

- Mỗi dòng là một JSON; schema ECS có `@timestamp`, `service.name`, `log.level`.
- Credential thử không xuất hiện trong console/file/index, kể cả dạng JSON có dấu
  ngoặc kép. Body/chứng từ bị loại; không tuyên bố regex che được mọi PII tự do.
- Filebeat chỉ ghi đúng data stream; không đọc dữ liệu, đổi template hoặc policy.
- Tìm được trace ID và status đã tạo; event sai schema/service không được index.
- Dừng ES không chặn request của service; sau khi ES trở lại queue có thể gửi tiếp.
- Kibana chỉ nghe loopback; dashboard có hướng dẫn query, không cần sửa frontend.

Chi tiết chạy, quyền và rollback nằm trong `infra/elastic/README_VI.md`.

## Trạng thái thực hiện

- Encoder, pipeline, Filebeat, quyền truy cập, lifecycle và kiểm thử runtime đã có.
- Lệnh `start` tự preflight, chờ Kibana available và tạo data view. Chạy lại giữ
  credential/data stream và không ghi đè cấu hình tùy chỉnh của view đang có.
- Cloud được thử trực tiếp nhưng chưa thể vận hành: Docker dùng VFS làm đầy đĩa;
  thử bản phân phối chính thức trực tiếp cũng dừng vì kernel không có
  `/proc/self/coredump_filter`. Không sửa vendor hoặc tắt kiểm tra để ép khởi động.
- Bật thường trực cần máy đích tương thích và quyền truy cập máy đó. Đây là điều
  kiện triển khai còn chặn, tách biệt với kết quả kiểm thử trên runner Linux đầy đủ.
