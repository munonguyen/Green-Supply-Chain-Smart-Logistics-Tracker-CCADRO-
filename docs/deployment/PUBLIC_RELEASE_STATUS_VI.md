# Trạng thái sửa các điểm chặn public

Nhánh `fix/public-release-session-and-deployment`, [PR #16](https://github.com/munonguyen/Green-Supply-Chain-Smart-Logistics-Tracker-CCADRO-/pull/16), đặt trên PR #15. Giữ Gateway/Eureka và 11 service, MySQL, năm role. Không merge, đổi DNS, mở firewall hoặc triển khai domain thật trong lần làm việc này.

**Cookie-only đã được triển khai và kiểm tra qua HTTPS. Bộ triển khai phải qua CI image thực và nghiệm thu máy đích trước khi mở public.** Xem [hướng dẫn vận hành](../../infra/domain/README_VI.md); [báo cáo audit cũ](DOMAIN_READINESS_VI.md) là baseline, không phải trạng thái sau các bản sửa dưới đây.

## Các thay đổi

- Refresh credential chỉ ở cookie HttpOnly/Secure/SameSite=Lax, host-only, path `/api/v1/auth`. Không trả field này trong JSON hoặc `toString`; frontend không đọc/ghi secret refresh trong storage, request body hay event. Giá trị localStorage cũ bị xóa. Access token vẫn ở localStorage, không tuyên bố đây là BFF hoặc đã giải quyết mọi rủi ro XSS.
- Refresh/login/register/logout dùng chung Web Lock. Giữ single-flight trong tab, dùng access marker để tránh xoay trùng giữa tab và thử lại với token vừa được xoay. Request của phiên cũ không được phát lại bằng tài khoản mới. Hồ sơ cũ bị ẩn khi tab khác đổi tài khoản; xác minh lại profile trước khi hiển thị. Reload có access JWT hết hạn vẫn thử cookie refresh. Trình duyệt không hỗ trợ Web Locks phải đăng nhập lại. Nên đóng tab JS phiên bản cũ khi rollout.
- Logout thất bại không xóa phiên hoặc điều hướng như đã thành công; có thông báo và cho thử lại. Backend dùng cookie để thu hồi session, xóa cookie khi hoàn tất. Login/register dọn phiên trước ở server; frontend không logout nhầm cookie vừa cấp.
- OPERATOR chỉ nhận DTO danh bạ tối thiểu trên cả `/users` và `/users/page`, không nhận nationalId, địa chỉ, email, ghi chú hay metadata bảo mật; không đọc danh bạ đã xóa. Admin và hồ sơ cá nhân vẫn dùng dữ liệu phù hợp. Không thay policy IAM thành quyền ghi cho Operator.
- Nâng dependency frontend theo peer tương thích, chuyển ESLint flat config, nâng Vite/Vitest/Router và vá Nimbus JWT 9.37.4. Không dùng `--force`/`--legacy-peer-deps`.
- Public pages ghi rõ MVP và số liệu minh họa; bỏ khẳng định đã cấp 648 chứng nhận/đã kiểm chứng WTW. CO₂ nghiệp vụ là ước tính TTW từ diesel khai báo, có giới hạn rõ ràng. Sửa menu mobile và contrast hero carbon.
- Có bộ Compose đầy đủ một máy, chỉ publish ingress 80/443. Frontend chỉ phục vụ static; ingress route API tới Gateway. Hai mạng private tách edge và service, cổng backend/DB/Redis/Kafka/Eureka/management không public. Chưa dùng sharding/read replica/HA.
- Ingress cuối dùng Nginx TLS. Candidate Caddy bị loại do quét image có High ở dependency Go, không giữ nó rồi bỏ qua cảnh báo. Image Alpine và MySQL/Python có bước cập nhật OS, khóa base digest, lưu image ID/JAR hash cuối và scan lại. Certificate thật được provision/renew ở host; preflight kiểm tra chain, hostname, key khớp và thời hạn.
- MySQL tách app/migration/backup credential. App không có DDL, chỉ Identity nhận JWT signer. Public key xác thực MySQL nằm ở volume riêng read-only cho client; không chia sẻ data/private key hoặc bật lấy RSA key tùy ý. Wrapper chuẩn bị quyền thư mục trước khi official entrypoint hạ quyền sang mysql; health yêu cầu init hoàn tất và public pin tồn tại.
- Startup tách infra → migration có giới hạn thời gian → business service → Gateway/web → ingress. Migration lỗi không được mở public rồi chờ người dùng gặp 503. Preflight từ chối cấu hình nguy hiểm, placeholder domain, thiếu tài nguyên hoặc Docker vfs.
- Backup SQL gzip mã hóa AES-GCM theo luồng, xác thực archive và đối chiếu bytes đọc lại từ remote. Retention local chỉ chạy sau khi offsite khớp; key ở nơi riêng. Restore chỉ vào container recovery được gắn nhãn và database chưa tồn tại, không DROP/overwrite.

## Bằng chứng cục bộ

| Phần | Kết quả | Phạm vi/giới hạn |
|---|---|---|
| Backend/SQL CI | [440 test, 184 kiểm tra nghiệp vụ đạt](evidence/release-core-ci.json) | 0 fail/error/skip; 17 module summary. Identity riêng 69 test; dữ liệu tổng hợp |
| Frontend | 329 test toàn bộ đạt ở CI; 15 test auth tập trung đạt | 74 file test; lint/build và Nginx smoke cũng đạt ở cùng job |
| npm | [Toàn graph: 0 cảnh báo](evidence/release-frontend-dependencies.json) | Theo advisory tại thời điểm quét; không phải cam kết CVE về sau |
| HTTPS/cookie/SSE/WSS | [26/26 đạt](evidence/release-nginx-browser-https.json) | Native Nginx cùng config ingress, Identity/Gateway/chat/notification production-origin, dữ liệu tổng hợp. HTTP client kiểm tra CA/SAN; Chromium pin đúng SPKI certificate test. Không phải domain Internet hoặc image acceptance |
| Public UI | [33 kiểm tra đạt](evidence/release-public-ui.json) | Chromium 1440/390/320 px, route thật, menu/notice, không có JS error; không phải Safari thật |
| Deploy guard/crypto | 14 test đạt | Từ chối publish cổng private, proxy/cookie/origin sai, tmpfs sai, secrets public, restore vào production; mã bị sửa/key sai/truncated/header sửa đều bị từ chối |
| SQL backup mới | [Diễn tập đạt](evidence/release-backup-drill.json) | Credential chỉ đọc; DB tổng hợp; so dữ liệu và view/trigger/routine/event, thử lại routine/trigger, chặn restore đè; đã xóa đúng fixture. Không phải remote provider hay image cuối |
| Own-profile concurrency smoke | [80/80 đúng, 4 account/8 đồng thời](evidence/release-profile-smoke.json) | p95 ~2,45 giây, dataset nhỏ, Cloud chia sẻ. Không chứng minh tải lớn hoặc SLA; không thay benchmark 50k vận đơn từng có 503 |
| Backend SCA mới | [312 component, 0 High/Critical, 5 Medium, 0 secret](evidence/release-backend-sca.json) | Trivy 0.77.0, DB CVE 15/12/2026; compile/runtime/provided inventory. Không phải scan image hoặc exploit validation |

Các lượt HTTPS 15 và 24 test trước được giữ riêng; 26 test với ingress Nginx cuối là bằng chứng auth mới hơn. Candidate Caddy và lượt CI thất bại không được gắn nhãn thành công. Các kiểm tra private không sửa dữ liệu nghiệp vụ hợp lệ của người dùng thật; fixture có thêm audit/session tổng hợp do login.

## CI triển khai thực

[Core-role CI tại `9bc4915`](https://github.com/munonguyen/Green-Supply-Chain-Smart-Logistics-Tracker-CCADRO-/actions/runs/49601009494) đã xanh cả ba job: backend/nghiệp vụ, frontend và setup. [Image CI cùng commit](https://github.com/munonguyen/Green-Supply-Chain-Smart-Logistics-Tracker-CCADRO-/actions/runs/49601009727) đã build/khởi động đủ bộ, migrate V001–V016 và bootstrap Admin thành công; lượt đó dừng tại xác minh certificate của harness HTTPS, chưa được tính là đạt image acceptance. Đã tái lập lỗi thiếu keyUsage của CA với X.509 strict và thêm bài TLS thật để ngăn tái diễn; không tắt verifier.

Workflow `Core roles and logistics carbon checks` chạy toàn backend, SQL/nghiệp vụ, frontend và startup 13 process. Workflow `Single-host domain release acceptance` build image cuối, chạy database rỗng/Flyway, restricted SQL, bootstrap, năm role, HTTPS cookie, private ports, rồi quét backend và từng image với CVE database mới. Action start kiểm tra report mới trong 48 giờ và đúng toàn bộ image ID. High/Critical chặn release, kể cả chưa có fixed version; không dùng cờ bỏ qua advisory cho qua CI.

Các lỗi đã bắt bằng image thực gồm: YAML tách `mode=1777` thành mount khác; JDBC thiếu server RSA pin; official MySQL entrypoint chạy init script bằng user mysql nên public-key volume cần chuẩn bị owner trước. Đã thêm guard/sửa startup. Không suy diễn các lượt native đạt thành bộ Docker đạt khi job image còn đỏ.

## Việc còn phải nghiệm thu trên máy đích

- Domain/IP/host chưa được cung cấp: chưa xác minh DNS A/AAAA, certificate/renewal, firewall từ ngoài, trusted hop thực hoặc máy đủ tài nguyên.
- Offsite storage/credential/key recovery/retention/lịch/cảnh báo và restore từ remote trên máy khác chưa được vận hành thật. Không nhận dữ liệu quan trọng trước bước này; chưa có PITR/SLA.
- Cần tải đại diện và ngân sách p95/pool/Redis/Kafka/slow query trên máy/dataset đích. Giữ pilot nhỏ; không công bố số user đồng thời từ smoke 80 profile request.
- Routing/GPS/email/payment vẫn sandbox/mock; chỉ mở provider thật sau test chữ ký/callback, đối soát và retry. Không gọi kết quả TTW khai báo là số đo CO₂e WTW đã kiểm toán.
- Năm Medium backend còn cần triage và lịch nâng: OpenTelemetry API/propagators và Apache HttpClient 4/5. Không tự coi việc tắt tracing/exporter là chứng minh hoàn toàn không thể khai thác. Các scan image có thể phát hiện thêm package OS/runtime; quyết định phát hành phải dựa trên kết quả image cuối.

Rollback giữ image/config/manifest trước và dữ liệu hiện tại. Không xóa volume, không down migration hoặc backdate commit.
