> Bổ sung mới: [sửa luồng hợp đồng, Kafka, phân quyền và HTTP](DOMAIN_WORKFLOW_HTTP_FIXES_VI.md).

> Bản sửa các lỗi tìm thấy trong lượt nghiệm thu mới: [PUBLIC_READINESS_REGRESSIONS_VI.md](PUBLIC_READINESS_REGRESSIONS_VI.md). Các số liệu bên dưới là baseline của PR #16.

# Trạng thái sửa các điểm chặn public

Nhánh `fix/public-release-session-and-deployment`, [PR #16](https://github.com/munonguyen/Green-Supply-Chain-Smart-Logistics-Tracker-CCADRO-/pull/16), đặt trên PR #15. Giữ Gateway/Eureka và 11 service, MySQL, năm role. Không merge, đổi DNS, mở firewall hoặc triển khai domain thật trong lần làm việc này.

**Mã nghiệp vụ đã qua CI: 458 test backend, 333 test frontend, 232 kiểm tra nghiệp vụ và 53 kiểm tra image/HTTPS. Cả 20 image cuối không có High/Critical tại thời điểm quét. Cookie-only đã được kiểm tra qua HTTPS; máy đích vẫn cần nghiệm thu trước khi mở public.** Xem [hướng dẫn vận hành](../../infra/domain/README_VI.md); [báo cáo audit cũ](DOMAIN_READINESS_VI.md) là baseline, không phải trạng thái sau các bản sửa dưới đây.

## Các thay đổi

- Refresh credential chỉ ở cookie HttpOnly/Secure/SameSite=Lax, host-only, path `/api/v1/auth`. Không trả field này trong JSON hoặc `toString`; frontend không đọc/ghi secret refresh trong storage, request body hay event. Giá trị localStorage cũ bị xóa. Access token vẫn ở localStorage, không tuyên bố đây là BFF hoặc đã giải quyết mọi rủi ro XSS.
- Refresh/login/register/logout dùng chung Web Lock. Giữ single-flight trong tab, dùng access marker để tránh xoay trùng giữa tab và thử lại với token vừa được xoay. Request của phiên cũ không được phát lại bằng tài khoản mới. Hồ sơ cũ bị ẩn khi tab khác đổi tài khoản; xác minh lại profile trước khi hiển thị. Reload có access JWT hết hạn vẫn thử cookie refresh. Trình duyệt không hỗ trợ Web Locks phải đăng nhập lại. Nên đóng tab JS phiên bản cũ khi rollout.
- Logout thất bại không xóa phiên hoặc điều hướng như đã thành công; có thông báo và cho thử lại. Backend dùng cookie để thu hồi session, xóa cookie khi hoàn tất. Login/register dọn phiên trước ở server; frontend không logout nhầm cookie vừa cấp.
- OPERATOR chỉ nhận DTO danh bạ tối thiểu trên cả `/users` và `/users/page`, không nhận nationalId, địa chỉ, email, ghi chú hay metadata bảo mật; không đọc danh bạ đã xóa. Admin và hồ sơ cá nhân vẫn dùng dữ liệu phù hợp. Không thay policy IAM thành quyền ghi cho Operator.
- Nâng dependency frontend theo peer tương thích, chuyển ESLint flat config, nâng Vite/Vitest/Router và vá Nimbus JWT 9.37.4. Không dùng `--force`/`--legacy-peer-deps`.
- Public pages ghi rõ MVP và số liệu minh họa; bỏ khẳng định đã cấp 648 chứng nhận/đã kiểm chứng WTW. CO₂ nghiệp vụ là ước tính TTW từ diesel khai báo, có giới hạn rõ ràng. Sửa menu mobile và contrast hero carbon.
- Có bộ Compose đầy đủ một máy, chỉ publish ingress 80/443. Frontend chỉ phục vụ static; ingress route API tới Gateway. Hai mạng private tách edge và service, cổng backend/DB/Redis/Kafka/Eureka/management không public. Chưa dùng sharding/read replica/HA.
- Ingress cuối dùng Nginx TLS. Candidate Caddy bị loại do quét image có High ở dependency Go, không giữ nó rồi bỏ qua cảnh báo. Image Alpine và MySQL có bước cập nhật OS, khóa base digest, lưu image ID/JAR hash cuối và scan lại. Certificate thật được provision/renew ở host; preflight kiểm tra chain, hostname, key khớp và thời hạn.
- MySQL tách app/migration/backup credential. App không có DDL, chỉ Identity nhận JWT signer. Public key xác thực MySQL nằm ở volume riêng read-only cho client; không chia sẻ data/private key hoặc bật lấy RSA key tùy ý. Wrapper chuẩn bị quyền thư mục trước khi official entrypoint hạ quyền sang mysql; health yêu cầu init hoàn tất và public pin tồn tại.
- Bộ migration chỉ đóng gói Flyway core/MySQL; không đưa bộ CLI đa database vào runtime. Kafka 4.4.0 được vá codec bằng artifact có checksum và kiểm thử produce/consume LZ4/Snappy thật. MySQL bỏ mysql-shell không dùng, giữ mysql/mysqldump và biên dịch gosu từ commit chính thức bằng Go đã vá. Công cụ bootstrap dùng Python Alpine được cập nhật OS.
- Payment phát hành một hóa đơn/vận đơn bằng khóa SQL, đọc giá và xe từ hồ sơ đã duyệt, giữ mã PayOS khi timeout và lưu UNKNOWN/REVIEW_REQUIRED. Có đối soát lệnh mở, hỏi lại lệnh đã khớp sau 24 giờ, chặn xóa vận đơn khi chưa xử lý tiền, kiểm soát hủy lệnh đã đóng chưa thu, và ghi nhận tiền đến muộn để xử lý thủ công. Hoàn tiền chỉ là ghi nhận chứng từ hoàn ngoài hệ thống, đầy đủ số tiền, mã duy nhất và audit; không chuyển tiền từ API này. Xem [phân tích bài viết và thiết kế payment](PAYMENT_REDESIGN_VI.md).
- Startup tách infra → migration có giới hạn thời gian → business service → Gateway/web → ingress. Migration lỗi không được mở public rồi chờ người dùng gặp 503. Preflight từ chối cấu hình nguy hiểm, placeholder domain, thiếu tài nguyên hoặc Docker vfs.
- Backup SQL gzip mã hóa AES-GCM theo luồng, xác thực archive và đối chiếu bytes đọc lại từ remote. Retention local chỉ chạy sau khi offsite khớp; key ở nơi riêng. Restore chỉ vào container recovery được gắn nhãn và database chưa tồn tại, không DROP/overwrite.

## Bằng chứng cục bộ

| Phần | Kết quả | Phạm vi/giới hạn |
|---|---|---|
| Backend/SQL CI baseline | [440 test, 184 kiểm tra nghiệp vụ đạt](evidence/release-core-ci.json) | Baseline trước payment mới; kết quả commit mới ở mục CI bên dưới |
| Frontend baseline | 329 test toàn bộ đạt ở CI; 15 test auth tập trung đạt | Kết quả trước panel payment mới; CI mới chạy cả panel đối soát |
| npm | [Toàn graph: 0 cảnh báo](evidence/release-frontend-dependencies.json) | Theo advisory tại thời điểm quét; không phải cam kết CVE về sau |
| HTTPS/cookie/SSE/WSS | [26/26 đạt](evidence/release-nginx-browser-https.json) | Native Nginx cùng config ingress, Identity/Gateway/chat/notification production-origin, dữ liệu tổng hợp. HTTP client kiểm tra CA/SAN; Chromium pin đúng SPKI certificate test. Không phải domain Internet hoặc image acceptance |
| Public UI | [33 kiểm tra đạt](evidence/release-public-ui.json) | Chromium 1440/390/320 px, route thật, menu/notice, không có JS error; không phải Safari thật |
| Deploy guard/crypto | 14 test đạt | Từ chối publish cổng private, proxy/cookie/origin sai, tmpfs sai, secrets public, restore vào production; mã bị sửa/key sai/truncated/header sửa đều bị từ chối |
| SQL backup mới | [Diễn tập đạt](evidence/release-backup-drill.json) | Credential chỉ đọc; DB tổng hợp; so dữ liệu và view/trigger/routine/event, thử lại routine/trigger, chặn restore đè; đã xóa đúng fixture. Không phải remote provider hay image cuối |
| Own-profile concurrency smoke | [80/80 đúng, 4 account/8 đồng thời](evidence/release-profile-smoke.json) | p95 ~2,45 giây, dataset nhỏ, Cloud chia sẻ. Không chứng minh tải lớn hoặc SLA; không thay benchmark 50k vận đơn từng có 503 |
| Backend SCA baseline | [312 component, 0 High/Critical, 5 Medium, 0 secret](evidence/release-backend-sca.json) | Kết quả sau thêm công cụ migration nằm trong CI mới |
| Payment/nghiệp vụ native mới | [232/232 đạt](evidence/release-payment-business-native.json) | 12 JVM riêng, schema tổng hợp đã xóa, JVM test đã dừng. Rate limiter tắt trong lượt kiểm tra nghiệp vụ này; không phải thử tải hoặc PayOS thật |
| UI đối soát payment | [15/15 đạt](evidence/release-payment-console-ui.json) | Chromium 1440/390/320 px, đọc API/SQL thật với hóa đơn tổng hợp đã xóa. Không submit lệnh tài chính từ UI |

Các lượt HTTPS 15 và 24 test trước được giữ riêng; 26 test với ingress Nginx cuối là bằng chứng auth mới hơn. Candidate Caddy và lượt CI thất bại không được gắn nhãn thành công. Các kiểm tra private không sửa dữ liệu nghiệp vụ hợp lệ của người dùng thật; fixture có thêm audit/session tổng hợp do login.

## CI triển khai thực

Mã nghiệp vụ đã kiểm tra: `97507752e95416ac922bccfce7fa632268f193de`. [Core-role CI](https://github.com/munonguyen/Green-Supply-Chain-Smart-Logistics-Tracker-CCADRO-/actions/runs/49685872169) xanh cả ba job; [image CI](https://github.com/munonguyen/Green-Supply-Chain-Smart-Logistics-Tracker-CCADRO-/actions/runs/49685872223) xanh cả hai job. Những commit chỉ cập nhật báo cáo sau đó không thay đổi mã nghiệp vụ đã kiểm tra.

| Kết quả cuối | Bằng chứng | Giới hạn |
|---|---|---|
| Backend 458/458, 0 fail/error/skip; frontend 333/333, 75 file, lint/build/static smoke; startup 13 Java process | [CI tổng hợp](evidence/release-final-core-ci.json) | 135 XML test report, 17 module có test; dữ liệu tổng hợp |
| Nghiệp vụ HTTP/IAM/SQL 232/232 | [CI nghiệp vụ](evidence/release-final-business-ci.json) | Gồm trả hàng rỗng, diesel khai báo, routing recovery, payment/credit/refund. Không dùng để công bố độ chính xác CO₂ thực địa hoặc tải lớn |
| 53/53 image/HTTPS/role/SQL/private-port/Kafka codec | [Image acceptance](evidence/release-final-image-https.json) | CA riêng được client tin cậy rõ ràng; không phải DNS/TLS Internet |
| 20 image, 0 High/Critical, 67 lần xuất hiện Medium và 1 Low | [Quét image cuối](evidence/release-final-images-sca.json) | Số lần xuất hiện có trùng advisory giữa các service; không đồng nghĩa không còn lỗ hổng |
| 314 component backend, 0 High/Critical, 5 Medium, 0 secret | [Backend SCA cuối](evidence/release-final-backend-sca.json) | Compile/runtime/provided; scan inventory không phải exploit validation |

Workflow core chạy toàn backend, MySQL/JPA, nghiệp vụ qua Gateway, frontend và startup 13 process. Workflow image build đủ bộ, migrate V001–V017 trên database rỗng, dùng tài khoản app không có DDL, bootstrap Admin, kiểm tra năm role, TLS/cookie và các cổng private; sau đó quét backend và toàn bộ 20 image cuối. Hai codec Kafka được chạy round-trip với broker thật. Action start yêu cầu report mới trong 48 giờ, đúng release và toàn bộ image ID. High/Critical chặn release, kể cả chưa có fixed version; không bỏ qua advisory để làm xanh CI.

Các lỗi đã bắt bằng kiểm thử thật gồm: mount tmpfs sai YAML; JDBC thiếu server RSA pin; quyền volume public key của MySQL; CA fixture thiếu keyUsage; MySQL trả số nhưng JPA method khai báo Boolean; hồ sơ APPROVED thiếu bản ký; và lỗi trả mã HTTP khi chứng từ hoàn trùng. Đã sửa và thêm guard/kiểm tra hồi quy. Các báo cáo image bị loại được giữ ở thư mục evidence để phân biệt với kết quả đã đạt.

## Việc còn phải nghiệm thu trên máy đích

- Domain/IP/host chưa được cung cấp: chưa xác minh DNS A/AAAA, certificate/renewal, firewall từ ngoài, trusted hop thực hoặc máy đủ tài nguyên.
- Offsite storage/credential/key recovery/retention/lịch/cảnh báo và restore từ remote trên máy khác chưa được vận hành thật. Không nhận dữ liệu quan trọng trước bước này; chưa có PITR/SLA.
- Cần tải đại diện và ngân sách p95/pool/Redis/Kafka/slow query trên máy/dataset đích. Giữ pilot nhỏ; không công bố số user đồng thời từ smoke 80 profile request.
- Routing/GPS/email/payment vẫn sandbox/mock; chỉ mở provider thật sau test chữ ký/callback, đối soát và retry. Không gọi kết quả TTW khai báo là số đo CO₂e WTW đã kiểm toán.
- Năm Medium backend còn cần triage và lịch nâng: OpenTelemetry API/propagators và Apache HttpClient 4/5. Không tự coi việc tắt tracing/exporter là chứng minh hoàn toàn không thể khai thác. Image cuối còn 67 lần xuất hiện Medium và 1 Low, xem báo cáo để triage theo package và service. Quyết định phát hành trên máy đích phải dựa trên scan mới và đúng image ID, không dùng report cũ cho bản build khác.

Rollback giữ image/config/manifest trước và dữ liệu hiện tại. Không xóa volume, không down migration hoặc backdate commit.
