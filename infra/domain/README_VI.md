# Triển khai một máy cho pilot

Bộ này chạy React/Nginx, Nginx TLS, Gateway/Eureka và **11 service nghiệp vụ**, MySQL primary, Redis và Kafka một broker. Chỉ ingress công bố 80/443. Không công bố 3306/6379/9092/8761 hoặc cổng service/management. Đây là pilot một máy, không có HA; chưa dùng sharding/read replica.

Các service chỉ có mạng nội bộ. Email ở sandbox, routing mock và thanh toán không tự xác nhận; không quảng bá các tích hợp này là vận hành thật. Muốn dùng provider thật phải bổ sung egress có kiểm soát, secret và nghiệm thu riêng. Không thêm CDN phía trước ingress nếu chưa thiết kế lại cách xác minh IP; Gateway chỉ tin địa chỉ Nginx ingress cố định `172.30.62.10`. Chọn subnet khác nếu máy đích đã dùng dải này, rồi đổi đồng bộ trusted proxy và chạy lại preflight.

## Trước khi chạy

- Một máy Linux/Docker Compose v2, khoảng 4 vCPU, **16 GiB RAM / 80 GiB SSD** để khởi điểm. Preflight yêu cầu Docker được cấp ít nhất 12 GiB RAM, còn 20 GiB disk và không dùng `vfs`. Đây là dự toán, không phải cam kết tải.
- Domain thật thuộc quyền quản lý, bản ghi A/AAAA đúng máy. Chỉ tạo AAAA nếu IPv6 hoạt động. Firewall/provider chỉ cho 80/443 và SSH từ nguồn quản trị. Docker có thể đi vòng UFW; phải kiểm tra từ máy ngoài.
- Checkout sạch của commit đã review, CI nghiệp vụ và `Single-host domain release acceptance` xanh. Giữ bản image/config/manifest trước để rollback. Không dùng file seed/reset hoặc account/password thử vào DB thật.
- Python với `scripts/domain-audit-requirements.txt`, và Maven/Java 17 ở máy build. Không đưa private config vào Git hoặc gửi nội dung `docker compose config`/`docker inspect` lên chat, vì có credential.

## Chuẩn bị release

Khởi tạo **một lần** vào nơi riêng ngoài checkout. `init-config.py` không ghi đè file hiện có, tạo các secret độc lập và signer 128 ký tự hex. Khi cập nhật release sau này, giữ secret cũ và cập nhật `RELEASE_TAG` sang commit mới trong bản config riêng của release. Thay password trong file không tự thay password ở volume MySQL/Redis cũ; cần kế hoạch rotation riêng.

```bash
python3 scripts/deployment/init-config.py --host "$VERDANT_DOMAIN" --email "$VERDANT_ACME_EMAIL" --output /etc/verdant/domain.env
python3 scripts/deployment/preflight.py --config /etc/verdant/domain.env --images infra/domain/images.lock.env
mvn -B -f backend/pom.xml verify
python3 scripts/deployment/release.py --config /etc/verdant/domain.env --images infra/domain/images.lock.env --manifest /etc/verdant/releases/current.json build
```

Thư mục `/etc/verdant` phải được người vận hành tạo và cấp quyền trước; file secret mode 600. Bản lock image hiện tại được resolve từ registry chính thức, giữ nguyên digest cho release. Muốn cập nhật base image:

```bash
python3 scripts/deployment/lock-images.py --output /etc/verdant/images-next.lock.env
```

Review/scan bản mới và chạy CI lại trước khi dùng. Không dùng `latest` hoặc âm thầm rebuild tag SHA đã phát hành. Manifest lưu local image ID và hash JAR; backup riêng manifest không chứa secret.

Quét đúng image sẽ chạy bằng `scan-images.py`; script lưu summary, chặn mọi High/Critical kể cả chưa có bản vá. Medium cần triage và lịch xử lý. Không suy diễn quét inventory là pentest. Java/Node/Nginx/MySQL/Redis/Kafka/Flyway/Python đều được khóa digest.

## Certificate HTTPS

Ingress dùng Nginx, không tích hợp CA cấp chứng chỉ trong process public. Caddy đã được thử nhưng quét image phát hiện High ở các dependency Go (có mục chưa có bản vá); bộ release chuyển sang Nginx TLS đã có luồng proxy được kiểm thử. Các image Alpine được cập nhật package trong lúc build rồi scan **image ID cuối**, vì digest base không bảo đảm package đã được vá tại thời điểm phát hành. Giữ chính image đã nghiệm thu khi chuyển máy; không rebuild một tag SHA đã phát hành.

Config khởi tạo có `TLS_DIRECTORY` và `ACME_DIRECTORY` cạnh file config. Người vận hành tạo các thư mục này; certificate `fullchain.pem` và key `privkey.pem` đặt trong TLS_DIRECTORY, key mode 600. Preflight production kiểm tra chain bằng trust store của host, hostname và ít nhất 7 ngày còn hiệu lực. Không dùng certificate test của CI cho domain thật.

Có thể cấp certificate đầu tiên bằng Certbot trên host với standalone khi cổng 80 chưa bị chiếm. Sau khi ingress chạy, HTTP `/.well-known/acme-challenge/` đọc từ ACME_DIRECTORY, nên renewal dùng Certbot webroot không cần dừng web. Sau renewal, deploy hook sao chép **nội dung thật** fullchain/key vào TLS_DIRECTORY và dùng action `reload-tls` của `release.py` để kiểm tra/reload Nginx. Không bind một symlink trỏ ra ngoài thư mục được mount. Theo dõi hạn certificate và kiểm thử `certbot renew --dry-run` trên host. Cài Certbot/lịch/hook phụ thuộc hạ tầng đích, chưa thực hiện trong Cloud này.

Sau khi build, chạy Trivy từ bản phát hành chính thức đã kiểm tra checksum và lưu report cho **đúng image ID** trên máy sẽ chạy:

```bash
python3 scripts/deployment/scan-images.py --config /etc/verdant/domain.env --images infra/domain/images.lock.env --trivy-bin /path/to/trivy --cache-dir /var/cache/verdant-trivy --output /etc/verdant/releases/current-sca.json
```

Action `start` yêu cầu `--scan-report`, đúng release và toàn bộ image ID, không có High/Critical và database CVE không cũ quá 48 giờ. Chỉ có file manifest hoặc CI của một bản build khác không đủ để mở public. `reload-tls` vẫn kiểm tra image manifest và certificate nhưng không yêu cầu chạy lại scan cho thao tác reload certificate.

## Khởi động và cấp Admin

Chỉ chạy trên máy/domain đã được chỉ định. Lệnh start mở ingress; certificate phải được provision và kiểm tra trước. Hiện công việc trong Cloud **chưa chạy lệnh này cho domain thật**.

```bash
python3 scripts/deployment/release.py --config /etc/verdant/domain.env --images infra/domain/images.lock.env --manifest /etc/verdant/releases/current.json start --scan-report /etc/verdant/releases/current-sca.json
python3 scripts/deployment/release.py --config /etc/verdant/domain.env --images infra/domain/images.lock.env --manifest /etc/verdant/releases/current.json bootstrap --admin-email "$VERDANT_ADMIN_EMAIL"
```

Bootstrap hỏi mật khẩu không echo, chỉ chạy khi bảng users rỗng và từ chối ghi đè tài khoản. MySQL init tạo ba credential: `verdant_app` chỉ CRUD/EXECUTE, `verdant_migrate` DDL trên schema và `verdant_backup` đọc/SHOW_ROUTINE. JDBC dùng public key do MySQL tạo, copy sang volume chỉ chứa public key và mount read-only; không bật allowPublicKeyRetrieval. Không mount data/private key vào app. Mạng DB được giả định private trên một host; public pin này không thay cho TLS VERIFY_IDENTITY/mTLS khi tách DB sang host khác. App không nhận root/migration password; chỉ Identity nhận JWT signer. Các service vẫn dùng chung schema trong MVP, nên đây không phải cách ly dữ liệu theo service hoàn toàn.

Flyway validate checksum, không baseline/clean DB. Với schema đã từng nhập thủ công nhưng chưa có lịch sử Flyway, **không chạy baseline tùy tiện**; đối chiếu migration trước. Không sửa migration đã phát hành. Khi cập nhật schema, dừng tác vụ ghi cần thiết và review tính tương thích; container migrate thành công không tự chứng minh mọi migration an toàn với dữ liệu thật.

## Topic Kafka và luồng nhận hợp đồng

Lệnh `release.py ... start` provision đủ topic nghiệp vụ/DLQ sau khi Kafka healthy, trước khi khởi động ứng dụng. Mỗi topic có 3 partition, replication factor 1 tương ứng một broker. Tạo lại là idempotent; topic hiện hữu khác layout sẽ chặn startup để người vận hành xem xét. Không bật lại auto-create và không dùng script topic của môi trường dev (cổng broker khác). Không dùng `docker compose up` thủ công để bỏ qua bước này.

Customer có thể nhận PDF qua cổng và lưu biên nhận đúng phiên bản, kể cả khi email ở sandbox. Bản ký vẫn phải qua người thẩm định độc lập; xác nhận nhận tài liệu không kích hoạt hợp đồng. Xem [luồng và mã HTTP](../../docs/deployment/DOMAIN_WORKFLOW_HTTP_FIXES_VI.md).

## Cookie/session

SPA và API cùng một HTTPS origin. Refresh token chỉ ở cookie HttpOnly/Secure/SameSite=Lax, host-only, path `/api/v1/auth`; JSON chỉ trả access token. Refresh dùng body `{}`; body refresh credential không được chấp nhận. Frontend xóa giá trị refresh cũ khỏi storage, không đọc/ghi hoặc phát token này qua event. Access token vẫn ở localStorage, nên phòng XSS vẫn cần thiết; đây chưa phải kiến trúc BFF toàn bộ token trong cookie.

Web Locks khóa refresh/login/logout giữa các tab. Trình duyệt thiếu Web Locks phải đăng nhập lại khi access token hết hạn. Lỗi logout từ server giữ phiên và thông báo chưa xác nhận; không hiển thị đăng xuất thành công giả. Rollout nên yêu cầu đóng tab của phiên bản frontend cũ; không bảo đảm client JS cũ đang chạy tuân thủ giao thức mới. Không cache HTML; asset có tên hash.

## Backup và khôi phục

Cài Python requirements trên host backup, cấu hình rclone remote **private ngoài máy ứng dụng**, credential mode 600, bucket/lifecycle khoảng 30 ngày theo nhu cầu. Lưu khóa AES 32 byte vào kho quản lý khóa hoặc nơi riêng, không cùng bucket/archive hoặc Git. Giữ bản recovery key ngoài host; mất khóa sẽ không thể giải mã.

```bash
python3 -c 'import os; p="/etc/verdant/backup.key"; f=os.open(p,os.O_WRONLY|os.O_CREAT|os.O_EXCL,0o600); os.write(f,os.urandom(32)); os.close(f)'
python3 scripts/deployment/backup.py --key /etc/verdant/backup.key create --config /etc/verdant/domain.env --images infra/domain/images.lock.env --output /var/backups/verdant --remote verdant-backups:production/verdant
```

Mỗi archive là SQL gzip mã hóa AES-256-GCM theo luồng, có metadata xác thực và tag. Dump InnoDB single-transaction, có trigger/routine/view/event; ngưng migration/DDL trong lúc backup. Không sao chép volume MySQL đang ghi. Chỉ xóa archive local đúng mẫu cũ hơn 7 ngày **sau khi backup mới được đọc lại từ remote và khớp SHA-256**; remote retention do lifecycle quản lý. `--local-only-drill` không phải backup production.

Các unit `verdant-backup.service/.timer` là mẫu cần cài/cập nhật đường dẫn trên host, tạo user/thư mục phù hợp, cấu hình rclone và quyền Docker. Quyền Docker tương đương quyền quản trị host; chỉ cấp cho người vận hành tin cậy. Theo dõi exit status, dung lượng, tuổi backup và cảnh báo khi lịch lỗi. Chưa cài lịch hoặc gửi cảnh báo thật từ Cloud này.

Restore chỉ chấp nhận **container MySQL khác**, label `io.verdant.restore-target=isolated`, đang chạy và không thuộc project `verdant`. Không publish cổng của container recovery; provision root secret riêng ngoài Git. Database trong archive phải chưa tồn tại; script không có DROP/overwrite. Dùng đúng phiên bản MySQL và tái tạo các tài khoản/definer theo policy trước nghiệm thu nghiệp vụ.

```bash
python3 scripts/deployment/backup.py --key /etc/verdant/backup.key verify --archive /path/to/archive.sql.gz.vgcm
python3 scripts/deployment/backup.py --key /etc/verdant/backup.key restore --archive /path/to/archive.sql.gz.vgcm --target-container verdant-recovery
```

Xác thực GCM thành công trước khi SQL được import. Recovery database lỗi được giữ riêng để điều tra, không tự dùng lại. Đối soát số bảng/dòng, trigger/routine/view, các quan hệ và quy trình nghiệp vụ trước cutover. Trước cutover sau restore, thu hồi các session cũ và đối soát trạng thái revocation/Redis; luân chuyển signer theo kế hoạch để tránh phục hồi lại quyền truy cập đã thu hồi sau thời điểm backup. Backup SQL không thay backup config/secret, file đính kèm ngoài DB hoặc lưu trữ Kafka; đối soát outbox/inbox và sự kiện chưa hoàn thành khi phục hồi. Chưa có PITR; lịch hằng ngày chỉ cho mục tiêu RPO khoảng 24 giờ khi lịch/remote thực sự hoạt động, chưa phải SLA. Đo RTO trên máy đích.

## Nghiệm thu từ bên ngoài và rollback

Kiểm tra bằng HTTPS không bỏ xác minh certificate: root/deep link, asset/cache, login năm role, nhiều tab/reload/refresh/logout, Origin sai, tenant, 429/Retry-After, body limit, SSE/WSS và ẩn đường kỹ thuật. Từ mạng ngoài xác nhận không vào cổng private; kiểm tra SAN/chain và renewal ACME. Dữ liệu quảng bá phải tiếp tục mang nhãn minh họa; báo cáo thật chỉ công bố phạm vi TTW đã triển khai.

Bắt đầu pilot ít người; đo throughput thành công/p95, 429/503, DB pool/locks/slow queries, disk, Redis memory, Kafka lag/DLT và outbox. Chưa có số đo cho phép tuyên bố hỗ trợ hàng nghìn user. Replica/sharding chỉ xét sau khi có nút thắt và thiết kế consistency/failover được nghiệm thu.

Rollback ứng dụng dùng image ID/config/manifest của release trước, không xóa volume hoặc chạy down migration. Không đổi secret/cluster ID khi dùng lại volume. Giữ đồng bộ volume mysql-auth-key với khóa RSA của MySQL; khi rotation phải cập nhật public pin theo quy trình có kiểm soát. Nếu schema không tương thích, dừng ghi và đối soát rồi dùng phương án recovery đã diễn tập; không tự phục hồi DB đè lên dữ liệu vừa phát sinh.
