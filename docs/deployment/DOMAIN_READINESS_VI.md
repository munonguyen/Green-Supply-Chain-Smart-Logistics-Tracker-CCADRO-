> Baseline audit trước khi sửa. Trạng thái và bằng chứng sau sửa nằm ở [PUBLIC_RELEASE_STATUS_VI.md](PUBLIC_RELEASE_STATUS_VI.md).

# Kiểm tra sẵn sàng triển khai domain — 15/12/2026

**Kết luận: chưa mở domain public cho người dùng thật.** Có thể chuẩn bị staging cô lập với dữ liệu tổng hợp. CI xanh chứng minh các kịch bản đã kiểm thử; không thay cho nghiệm thu HTTPS, bí mật, cổng mạng và dữ liệu trên máy đích.

Nền kiểm tra: `f34f544` của PR #14; nhánh audit `audit/domain-launch-readiness`. Giữ 11 service nghiệp vụ, Gateway/Eureka, MySQL và năm role. Chưa nhận thông tin domain/máy chủ, vì vậy chưa thay DNS, cấp certificate thật, mở firewall hoặc triển khai ra Internet.

## Bằng chứng đã kiểm chứng

| Phần | Kết quả | Giới hạn |
|---|---|---|
| CI nền | [Run 49445189972](https://github.com/munonguyen/Green-Supply-Chain-Smart-Logistics-Tracker-CCADRO-/actions/runs/49445189972) xanh cả ba job | Là commit nền, không tự coi là CI cho thay đổi audit mới |
| Backend CI | 428 test, 130 suite, không fail/error/skip | Gồm Redis/MySQL và broker fixture; không phải mọi API đã được pentest |
| Nghiệp vụ CI | 184 kiểm tra đạt | Vận đơn, tuyến/phân công, pre-trip, giao nhận, chu kỳ/chạy rỗng, nhiên liệu, carbon, quyền và các guard; dữ liệu tổng hợp, admission tắt riêng ở fixture nghiệp vụ |
| Frontend CI | Lint, 316 test và build đạt | Không chứng minh các nội dung quảng bá là số liệu thật |
| Bản sửa backend audit | Gateway 51 và Identity 64 test đạt | Có thêm 7 ca startup production; Redis thật bật cho Gateway |
| Runtime hiện hành | [43 kiểm tra đạt](evidence/runtime-boundaries.json) | Login/read và POST IAM rỗng bị từ chối; không tạo thao tác nghiệp vụ/tài chính hợp lệ |
| Web tĩnh/Nginx | [16 kiểm tra đạt](evidence/static-proxy.json) | Bản build thật, deep link, cache, MIME, headers, chặn đường kỹ thuật, proxy API; HTTP private, không phải domain thật |
| MySQL restore | [110 bảng / 466 dòng khớp](evidence/mysql-restore.json), 25 trigger, 1 routine, 2 view | Restore sang schema mới, so fingerprint; mã hóa AES-256-GCM, từ chối bản mã bị sửa; chưa phải PITR/offsite/RTO production |
| HTTPS/auth production cục bộ | [14/15 kiểm tra đạt, 1 lỗi bảo mật](evidence/https-auth.json) | Certificate SAN localhost được client kiểm tra nghiêm ngặt; có **lỗi refresh token trong JSON**, không coi lượt này là đạt an toàn phát hành |

Script restore không sửa schema nguồn và đã xóa đúng schema restore do nó tạo. Dữ liệu nguồn vẫn online, fingerprint khớp trong khoảng snapshot yên lặng được quan sát; không suy diễn kết quả này cho tải ghi production. Khóa và archive của drill giữ riêng, không commit. Thời gian khoảng 26 giây là số đo cục bộ, không phải cam kết phục hồi.

## Những điểm chặn hoặc cần xử lý

| Mã | Mức | Phát hiện cụ thể | Trạng thái/hành động |
|---|---|---|---|
| D01 | P0 public | Refresh token vẫn được trả trong JSON dù có HttpOnly cookie. `AuthController.authenticate/refresh` trả nguyên `AuthenticationResponse`; frontend `api.js` và `AuthContext.jsx` lưu `ccadro_refresh_token` trong localStorage. HTTPS probe xác nhận field này có giá trị. | **Chưa sửa trong audit này.** Cần chuyển đồng bộ backend + frontend sang cookie-only, giữ single-flight/cross-tab rotation, kiểm thử phiên hết hạn, reload, mất mạng và logout. Không chỉ ẩn field rồi làm hỏng refresh phía client. |
| D02 | P0 triển khai | `docker-compose.yml` mới có MySQL/Redis/Kafka; `infra/gateway/compose.production.yaml` chỉ là overlay Gateway/registry/edge, chưa là bộ triển khai web + 11 service hoàn chỉnh. Frontend template hiện chỉ HTTP. | Chốt một cấu hình triển khai đầy đủ theo hạ tầng đích. Không lấy compose lab/mock hoặc `make start` làm deployment production. |
| D03 | P0 nếu lộ cổng | Gọi trực tiếp private asset/tracking không credential nhận 200. Nhiều service tin `X-Auth-*`; Gateway chặn giả mạo nhưng không bảo vệ đường đi vòng. | Cloud đang bind 11 service ở loopback. Máy đích phải chỉ công bố ingress, không publish service/registry/DB/Redis/Kafka/management. Xác minh từ bên ngoài; giới hạn workload được vào mạng private. |
| D04 | P0 public | Thiếu domain/IP/cấu hình host thật, nên chưa xác minh DNS, SAN/renewal TLS, IP proxy đáng tin, CORS và cookie trên trình duyệt tại domain. | Thống nhất exact HTTPS origin cho Gateway, Identity và chat; cấp certificate thật và kiểm tra renew. Không tin forwarding header tùy ý hoặc dùng `curl -k` để nghiệm thu. |
| D05 | P0 nội dung public | `CarbonStatsPage.jsx` hiển thị “648 chứng nhận ISO 14083 đã cấp”; `landingContent.js`, `NetZeroPage.jsx` và footer có nội dung như đã được kiểm chứng. Đây là dữ liệu/nội dung minh họa, không có bằng chứng cấp chứng nhận. | Ghi rõ bản demo/số liệu minh họa, bỏ tuyên bố đã chứng nhận/đo thực địa. MVP hiện là ước tính CO₂ diesel từ nhiên liệu khai báo, phạm vi TTW; không quảng bá thành CO₂e WTW đã kiểm toán. |
| D06 | P0/P1 theo khả năng khai thác | [Audit npm mới](evidence/frontend-dependencies.json): 16 package entry (3 Critical, 4 High, 9 Moderate); runtime graph có 4 entry (3 High, 1 Moderate), không có Critical. | Triage/vá theo advisory, chạy lại regression. Critical chủ yếu ở công cụ dev/test; `ws` là nhánh Node, không tự chứng minh chạy trong browser. SSR advisory không đồng nghĩa SPA đang dùng SSR. Không dùng `audit fix --force` để đổi major không kiểm thử. |
| D07 | P0 trước dữ liệu thật | Đã có restore drill hiện tại, nhưng chưa có backup offsite, quản lý khóa độc lập, retention, lịch chạy/cảnh báo và RPO/RTO được chốt trên máy đích. | Thiết lập backup tự động, tách khóa và nơi lưu; restore lại vào máy/schema độc lập trước khi nhận dữ liệu thật. Replication không thay backup. |
| D08 | P1 | Các tích hợp routing, GPS, email và payment chưa được nghiệm thu provider thực. OSRM công cộng không bảo đảm tuyến xe tải; các cờ sandbox hiện phù hợp demo. | Giữ nhãn demo/ước tính; không mở tính năng gửi thật/thu tiền trước nghiệm thu callback/chữ ký, đối soát và xử lý retry bằng sandbox chính thức. |
| D09 | P1 | Benchmark search/burst 50.000 vận đơn trước đây còn lỗi 503. Mẫu 20 request profile trên 4 tài khoản không chứng minh số user production. | Chốt tải mục tiêu và đo lại trên máy/dataset đích; gồm successful throughput/p95, 429/503, pool wait, DB locks, Kafka lag/DLT/outbox. |
| D10 | P1 | OPERATOR được đọc danh bạ `/users` theo policy hiện tại, nhưng DTO có nationalId/workAddress/notes và thông tin khóa tài khoản. Không phải quyền ghi IAM. | Rà soát nhu cầu, dùng DTO danh bạ tối thiểu và tách dữ liệu nhân sự nhạy cảm. Không kết luận “Ops không được đọc users” chỉ từ menu UI. |
| D11 | P1 | Chưa có SCA backend/container **mới** cho image sẽ phát hành. Báo cáo backend cũ dùng database CVE ngày 11/12; CI nghiệp vụ không thay quét dependency/image. | Tạo SBOM và quét graph/image của đúng image digest trước phát hành; không tái sử dụng báo cáo cũ như kết quả mới. |
| D12 | P0 vận hành tại máy này | Cloud 32 GB gần đầy; thử tạo container Nginx riêng gặp giới hạn `vfs`/disk. Đã bỏ bản JAR build trùng sau khi xác minh bản immutable đang chạy, giữ dữ liệu và dịch vụ chính. | Chưa nghiệm thu image Docker cuối ở Cloud này. Proxy đã kiểm tra bằng Nginx native user-local; cần máy/CI đủ disk và cảnh báo dung lượng. Không trỏ public vào máy đang gần đầy. |

Nguồn: `frontend/src/services/api.js:36`, `frontend/src/context/AuthContext.jsx:1583`, `backend/identity-service/src/main/java/com/ccadro/identity/controller/AuthController.java:81`, `frontend/src/systems/public/features/marketing/CarbonStatsPage.jsx:101`, `frontend/src/systems/public/shared/landingContent.js:113`, `backend/asset-service/src/main/java/com/ccadro/asset/controller/AssetController.java:36`.

## Bản sửa đã thực hiện

- Gateway production từ chối khởi động nếu môi trường cũ bật lại JWT qua query hoặc tắt rate limiter. Identity production từ chối cookie không Secure và signing key ngắn hơn 64 byte. Không in giá trị khóa trong lỗi. Profile local giữ tương thích.
- Bổ sung ignore context Docker để tránh gửi node_modules, `.env*`, file khóa/chứng chỉ và log vào build. Frontend dùng Node 22 phù hợp CI, chỉ `npm ci`; không tự chuyển sang `npm install` khi lockfile lỗi.
- Nginx web tĩnh có security headers, không nhân đôi header API, chặn đường kỹ thuật, access log không ghi URL/query và raw error bị tắt, HTML phải revalidate, assets có cache dài, deep link đúng và không replay mutation từ proxy một upstream. Đây chưa phải TLS/domain deployment hoàn chỉnh.
- Thêm kiểm tra Nginx vào CI và script `scripts/verify-static-domain.py`; thêm drill MySQL ở `infra/gateway/mysql-domain-restore.py`. Không thay migration hoặc công thức carbon.

Hai lượt HTTPS đầu khởi chạy probe khi mới Gateway ready, Identity chưa ready nên nhận 503; đã sửa harness để chờ cả hai. Kết quả lỗi giữa các lượt được lưu riêng. Bài học triển khai: readiness của Gateway không có nghĩa toàn bộ downstream đã sẵn sàng. Sau khi sửa harness, login HTTPS thành công và phát hiện lỗi refresh JSON nêu ở D01; không che lỗi này bằng trạng thái “pass”.

## Kiến trúc khởi điểm phù hợp MVP

```mermaid
flowchart LR
  U[Người dùng] --> TLS[Ingress HTTPS: domain thật]
  TLS -->|trang / assets| WEB[React build / Nginx]
  TLS -->|API / SSE / WSS| GW[Gateway]
  GW --> APP[11 service nghiệp vụ]
  APP --> DB[(MySQL primary)]
  GW --> R[(Redis)]
  APP --> R
  APP --> K[Kafka một broker cho pilot]
  E[Eureka private] -. khám phá .- APP
  DB --> B[Backup mã hóa ngoài máy]
```

Có thể bắt đầu với một VPS, một instance/service, MySQL primary và Kafka RF=1 cho pilot nhỏ; **không tuyên bố HA**. Giữ microservices theo yêu cầu, chưa thêm sharding/read replica. Replica chỉ dùng khi có nhu cầu và đo được lag/failover/pool budget. Khởi điểm tham khảo 4 vCPU/16 GB RAM/80 GB SSD, build image ở CI; đây là dự toán tài nguyên, không phải SLA hoặc kết quả load test.

Ingress phải ghi đè `X-Verified-Client-IP`/`X-Verified-Proto` theo kết nối đã kiểm chứng; Gateway chỉ tin IP socket của proxy được cấu hình. Nếu thêm CDN hoặc nhiều hop proxy, phải rà lại chuỗi tin cậy. Khuyến nghị một origin cho SPA/API để đơn giản cookie/CORS. Không đưa UI qua API-only edge rồi chờ Gateway tự phục vụ React. Giữ chat ticket/polling/websocket vào cùng chat process cho đến khi có thiết kế scale phù hợp.

## Thứ tự để mở domain

1. Sửa D01, nội dung D05; triage/vá D06 và chạy lại các kiểm thử liên quan. Chuẩn bị dữ liệu staging tổng hợp, không dùng tài khoản/password mẫu cho public.
2. Chốt máy chủ/domain và bộ triển khai đầy đủ. Build từ commit đã review, khóa dependency, tag image theo SHA/digest; không dùng mock service. Chỉ ingress công bố 80/443; SSH giới hạn nguồn.
3. Tạo bí mật riêng; runtime account DB chỉ có quyền cần thiết, migration account tách riêng. Migrate/validate theo Flyway V001–V016 và bootstrap Admin duy nhất trên DB rỗng. Không chạy script seed/reset tài khoản thử vào DB thật.
4. Thiết lập DNS A/AAAA đúng IP (chỉ tạo AAAA khi IPv6 hoạt động), certificate SAN/renewal và redirect HTTPS. Chọn profile production cho Gateway/Identity, query bearer false, quota true, Secure cookies true, exact HTTPS origins đồng bộ.
5. Nghiệm thu từ bên ngoài: root/deep links/assets; không thấy cổng private; technical paths bị chặn; 5 role; cookie refresh/logout và nhiều tab; giả header; hai tenant; WSS/Socket.IO và SSE qua HTTPS; giới hạn upload/body và 429/Retry-After. Không chỉ kiểm tra trang login tải được.
6. Backup offsite và restore trên target, log rotation, cảnh báo disk/DB pool/Kafka lag/DLT và smoke theo lịch. Chạy tải đại diện; mở pilot ít người rồi tăng dần theo số đo.

Rollback phải giữ bộ image/config trước đã kiểm thử và backup. Bản sửa audit này không đổi schema; không chạy “down migration” hay xóa volume khi rollback. Nếu đã có dữ liệu mới, dừng ghi và đối soát trước khi khôi phục DB, không chuyển ngược tùy tiện.

## Chạy lại kiểm tra

```bash
npm --prefix frontend run build
python3 scripts/verify-static-domain.py --output /tmp/static-domain.json
```

Mặc định dùng Nginx Docker cùng mock upstream trả 401; không phải test IAM. Trong Cloud thiếu disk đã dùng `--nginx-bin /path/to/nginx --gateway-url http://127.0.0.1:18888` để kiểm tra config với Gateway thật. Không có bước nào tự đổi DNS hoặc publish site.

Drill MySQL cần môi trường Python cài `scripts/domain-audit-requirements.txt`, Docker và `E2E_MYSQL_ROOT_PASSWORD` ngoài version control; chỉ chấp nhận state fixture có schema `gateway_release_e2e_<8 hex>`. Chạy `infra/gateway/mysql-domain-restore.py --help` trước. Guard tên chỉ giảm nhầm lẫn, không chứng minh một DB là an toàn để thử. Không dùng script này như công cụ backup production.
