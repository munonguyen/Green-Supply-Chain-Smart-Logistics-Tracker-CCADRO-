# Thiết kế payment phù hợp MVP

Nguồn đối chiếu: bài Tips JavaScript ngày 14/12/2026, [liên kết người dùng gửi](https://www.facebook.com/share/1LgmCvg71X/?mibextid=wwXIfr), bài gốc có ID `1897716312360728`. Đã đọc phần nội dung công khai bằng trình duyệt ngày 15/12/2026. Bài là hướng dẫn kỹ thuật, không thay thế đặc tả tích hợp của PayOS.

## Đối chiếu và quyết định

| Rủi ro trong bài | Trước khi sửa | Cách xử lý MVP |
|---|---|---|
| Bấm nhiều lần | PayOS đã có unique order theo doanh nghiệp/vận đơn; bước tạo hóa đơn vẫn có thể trùng | Khóa hàng MySQL theo doanh nghiệp/vận đơn khi phát hành; trả lại hóa đơn hiện có; giữ nguyên mã PayOS khi retry |
| API cổng chậm làm giữ DB transaction | PayOS đã reserve rồi commit trước HTTP | Giữ cách này; kiểm tra hồi quy để cuộc gọi HTTP nằm ngoài transaction |
| Timeout bị hiểu thành thất bại | Giữ mã đơn nhưng chưa có trạng thái đối soát lưu bền | Lưu `UNKNOWN`, hỏi lại mã cũ; tuyệt đối không suy luận chưa thu tiền hoặc tự tạo mã mới |
| Webhook trùng/trễ/mất | Webhook có chữ ký, hỏi lại PayOS, khóa invoice, tạo bằng chứng một lần | Dùng cùng hàm chốt tiền cho webhook, kiểm tra chủ động và lịch kiểm tra lại; kết quả không khớp chuyển cần đối soát |
| Hủy đúng lúc khách trả | Chưa phân biệt hủy và hoàn | Chỉ hủy lệnh chưa gửi hoặc đã xác minh đóng, chưa nhận tiền trong 5 phút gần nhất. Chặn xóa vận đơn chưa hoàn thành khi còn nghĩa vụ tài chính, kể cả hóa đơn đã lưu trữ. Tiền về muộn phải được ghi nhận và giữ cảnh báo để ADMIN xử lý |
| Hoàn trùng / quá số tiền | API có thể đổi mọi trạng thái thành REFUNDED | Chỉ ghi nhận hoàn toàn phần từ PAID, yêu cầu mã hoàn duy nhất, đúng tổng tiền và lý do; retry cùng chứng từ trả lại kết quả; đây là ghi nhận hoàn ngoài hệ thống, không tự chuyển tiền |
| Không đối soát | Chỉ webhook | Kiểm tra các lệnh còn mở theo lô nhỏ; hỏi lại lệnh đã khớp sau 24 giờ, có thời điểm kiểm tra/lease và retry trễ; ADMIN/customer có thể yêu cầu hỏi lại lệnh của mình |
| Giá do client gửi | Checkout chỉ kiểm tra cước, ưu đãi còn lấy từ request | Đọc giá hợp đồng chuyến, doanh nghiệp/vận đơn và loại nhiên liệu từ SQL; client chỉ gửi dữ liệu để phát hiện giao diện cũ |

## Phạm vi

Giữ payment-service, MySQL và outbox Kafka hiện có; không thêm wallet, service tài chính, sharding hoặc sổ cái ngân hàng. Số liệu tài chính tính cả hóa đơn đã lưu trữ; thao tác lưu trữ không xóa tiền khỏi tổng đối soát. VND dùng số nguyên, phép tính tỷ lệ dùng BigDecimal và làm tròn HALF_UP. Phát hành một hóa đơn cho một vận đơn trong MVP; dữ liệu cũ có nhiều hóa đơn phải đối soát, không tự xóa/gộp.

Trạng thái hóa đơn: `PENDING`/`NET30_CREDIT` → `PAID` → `REFUNDED`; `PENDING`/`NET30_CREDIT` → `CANCELLED` khi chưa có lệnh nhà cung cấp hoặc đã hỏi lại và xác nhận lệnh đóng, chưa nhận tiền trong 5 phút gần nhất. Không tạo lệnh thu mới từ hóa đơn hủy/hoàn. Nếu PayOS xác minh tiền đến muộn cho hóa đơn hủy, ghi nhận PAID với nguồn VERIFIED_PAYOS_LATE và giữ REVIEW_REQUIRED; không mở lại vận chuyển. ADMIN kiểm tra và ghi nhận hoàn ngoài hệ thống bằng chứng từ duy nhất. Thay đổi thương mại cần ADMIN xử lý riêng.

Trạng thái nhà cung cấp và trạng thái hóa đơn lưu riêng. `UNKNOWN` là chưa xác định kết quả, không phải lỗi thu tiền đã chắc chắn. Tiền về cho vận đơn đóng cũ phải hiện cảnh báo để ADMIN xử lý hoàn có chứng từ; không mở lại vận chuyển. MVP không tự chuyển tiền hoàn. Tiền đã được PayOS xác minh nhưng hồ sơ chưa thể chốt phải có trạng thái `REVIEW_REQUIRED`, giữ tham chiếu để xử lý, không tạo lệnh thay thế.

Mọi thay đổi hóa đơn, audit và bằng chứng/outbox phải commit cùng transaction SQL. Cuộc gọi nhà cung cấp luôn nằm ngoài transaction đó. Email lỗi không được thu tiền lại. Việc hỏi PayOS không thay thế đối chiếu sao kê ngân hàng/settlement: bước đó cần người vận hành và tài khoản nhà cung cấp thật. Trang redirect chỉ hiển thị tiến độ; không dùng query trên URL để công nhận đã trả tiền.

## Nghiệm thu

- Unit: chữ ký sai, sai tiền/VND/đơn/link, callback trùng, timeout + retry cùng mã, reconcile khi mất webhook, gọi mạng ngoài transaction, trạng thái cuối không bị callback cũ đảo ngược.
- MySQL + HTTP: nhiều yêu cầu phát hành đồng thời chỉ một hóa đơn; giá giả không ghi SQL; hủy nợ giải phóng đúng MSA một lần; không hoàn hóa đơn chưa trả; hoàn trùng cùng chứng từ một lần và chứng từ khác bị chặn; sai role/khác doanh nghiệp bị từ chối.
- UI: phân biệt chờ/chưa rõ/cần đối soát/đã trả/hủy/hoàn; nút hỏi lại không phát sinh lệnh thu mới; mobile và style nội bộ dùng thành phần hiện có.
- Live PayOS, webhook công khai, sao kê độc lập, chuyển tiền hoàn và SLA/RPO/RTO chỉ được công nhận sau nghiệm thu riêng trên hạ tầng/domain và tài khoản nhà cung cấp thật. Các kiểm thử trong PR chỉ dùng dữ liệu tổng hợp và provider giả lập.

## Luồng thực hiện

```mermaid
flowchart TD
  A[Hợp đồng chuyến đã duyệt] --> B[Khóa phát hành theo doanh nghiệp và vận đơn]
  B --> C{Đã có hóa đơn?}
  C -->|Có| D[Trả hóa đơn hiện có]
  C -->|Chưa| E[Đọc giá và xe từ SQL, tạo hóa đơn và audit]
  E --> F[Commit]
  D --> G[Reserve mã PayOS duy nhất và commit]
  F --> G
  G --> H[Gọi PayOS ngoài transaction DB]
  H -->|Timeout| I[UNKNOWN: kiểm tra lại mã cũ]
  H -->|Có link| J[Khách thanh toán trên PayOS]
  J --> K[Webhook có chữ ký hoặc lịch hỏi lại]
  I --> K
  K --> L{PayOS xác nhận đúng đơn và đủ tiền?}
  L -->|Chưa rõ hoặc không khớp| M[Cần đối soát, không thu lại]
  L -->|Khớp| N[Khóa hóa đơn, chốt PAID và audit và bằng chứng/outbox]
  N --> O[Commit rồi gửi biên nhận qua Kafka]
  N --> P[ADMIN ghi nhận chứng từ hoàn toàn phần ngoài hệ thống]
  P --> Q[Khóa hóa đơn, mã hoàn duy nhất, lưu REFUNDED]
  J -->|Lệnh đóng hoặc hết hạn| R[Hỏi lại PayOS]
  R --> S{Đã đóng và chưa nhận tiền, kết quả còn mới?}
  S -->|Có| T[ADMIN hủy hóa đơn]
  S -->|Chưa rõ| M
  T --> U{Tiền đến muộn đã được PayOS xác minh?}
  U -->|Có| V[Ghi nhận PAID với nguồn LATE và giữ cảnh báo]
  V --> P
```

## Kết quả kiểm tra trước nghiệm thu provider

Bản native tại commit `9750775` đã chạy qua 232 kiểm tra nghiệp vụ, gồm cả phát hành trùng, chứng từ trùng, rollback, công nợ MSA, hủy lệnh và đóng vận đơn. Có 5 bài SQL/JPA thật để kiểm tra kiểu dữ liệu JDBC, lưu chứng từ, rollback, hoàn trùng và độ mới của trạng thái nhà cung cấp. Unit kiểm tra tiền về muộn sau hủy phải ghi nhận nguồn `VERIFIED_PAYOS_LATE` và giữ cảnh báo, không mở lại vận chuyển.

Luồng hoàn hiện chỉ hỗ trợ **hoàn toàn phần được thực hiện ngoài hệ thống rồi ghi nhận chứng từ**. Chưa có API chuyển tiền hoàn tự động, hoàn một phần hoặc đối chiếu settlement/sao kê ngân hàng tự động. Giữ sandbox cho tới khi nghiệm thu tài khoản, hạn mức, callback công khai và kịch bản đến muộn trên provider thật. Đây là giới hạn vận hành của MVP, không dùng số lượt test làm chứng nhận tài chính.

[CI cuối cho mã nghiệp vụ 9750775](https://github.com/munonguyen/Green-Supply-Chain-Smart-Logistics-Tracker-CCADRO-/actions/runs/49685872169) đã đạt 458 test backend, 333 test frontend, 232 kiểm tra nghiệp vụ và startup 13 Java process. [CI image](https://github.com/munonguyen/Green-Supply-Chain-Smart-Logistics-Tracker-CCADRO-/actions/runs/49685872223) đạt 53 kiểm tra triển khai và quét đủ 20 image với 0 High/Critical. Chi tiết cảnh báo Medium và việc còn phải nghiệm thu được giữ trong [trạng thái public](PUBLIC_RELEASE_STATUS_VI.md).
