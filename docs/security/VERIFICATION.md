# Kết quả kiểm chứng bản sửa

Đã kiểm chứng trên nhánh `codex/integrate-all-branches`, từ nền `b3470b3`. [Báo cáo JSON](verification.json) chứa số ca thực thi, kết quả theo suite và các kiểm tra HTTP. Không chứa mật khẩu, token, chữ ký callback hay nội dung hồ sơ.

| Kiểm tra | Kết quả | Phạm vi |
|---|---:|---|
| Backend | **352 đạt / 107 suites**, 0 lỗi, 0 bỏ qua | Tổng hợp báo cáo mới nhất của từng suite qua các lượt build theo module; các module phụ thuộc cũng đã được kiểm tra. |
| Frontend | **265 đạt / 59 files**, 0 lỗi, 0 bỏ qua | Bộ đầy đủ; sau khi bỏ callback trình duyệt cũ, chạy lại 19 ca bị ảnh hưởng đều đạt. Các ca chạy lại không cộng thêm vào 265. |
| Lint và production build | Đạt | Build vẫn cảnh báo gói JavaScript chính lớn: 3.07 MB, gzip 792 KB; chưa chứng minh tốc độ tải trên thiết bị di động. |
| HTTPS | **6 kiểm tra đạt** | Caddy thật, CA nội bộ có xác minh chuỗi chứng chỉ, upstream kiểm soát; chặn actuator/internal/docs/readiness từ bên ngoài. |
| HTTP qua Gateway + Identity thật | **18 kiểm tra đạt** | Đăng ký/đăng nhập fixture, phân quyền catalogue, nộp hồ sơ PDF, link riêng tư, chặn sai người/thiếu JWT, xoay refresh 3 lần và thu hồi phiên khi phát lại token đầu tiên. |
| Compose production | Cú pháp hợp lệ | Đã kiểm tra cấu hình; chưa triển khai toàn bộ stack production hay cấp chứng chỉ công khai. |
| Đối chiếu nhánh lịch sử | **53/53 đạt** | Snapshot trong manifest, thông qua ánh xạ lịch sử đã lưu; cây nguồn cũ/mới giống hệt và SHA mới nằm trong lịch sử HEAD. Không khẳng định mọi nhánh được tạo sau snapshot đã được nhập. |

Các suite tích hợp bắt buộc đã thực sự chạy với dịch vụ dữ liệu thật:

| Suite | Số ca |
|---|---:|
| MySqlIntegrationTest | 2 |
| WarehouseIntegrityIntegrationTest | 11 |
| RefreshRotationMySqlTest | 3 |
| DispatchRegistrationMySqlTest | 2 |
| CarbonAccountingMySqlTest | 2 |
| VnpayMySqlTest | 5 |
| CatalogCacheRedisTest | 1 |
| ChatIntegrationTest (MongoDB) | 7 |

33 ca trên nằm trong tổng 352 backend. Chúng bao phủ cạnh tranh cập nhật, dùng lại chứng từ/tham chiếu, ghi nhận duy nhất, rollback khi ghi bằng chứng thất bại và phân tách quyền. Các ca VNPay sử dụng chữ ký kiểm thử và giao dịch MySQL thật, không thực hiện chuyển tiền thật. Chứng từ PDF dùng trong kiểm tra HTTP là fixture trống, không phải hợp đồng có giá trị pháp lý.

## Chạy lại

GitHub Actions thực thi migrations trên MySQL mới trước backend test, chạy các dịch vụ Redis/MongoDB riêng, kiểm tra bắt buộc các suite tích hợp không bị bỏ qua và lưu JUnit artifacts. Frontend chạy `npm ci`, lint, test và build; job HTTPS chạy `scripts/check-caddy-boundary.py`. Thông tin tài khoản CI trong workflow chỉ dùng cho dịch vụ tạm thời của runner.

Để kiểm tra báo cáo backend local sau khi cấu hình database kiểm thử riêng và chạy Maven:

```sh
python3 scripts/ci-test-summary.py backend --json test-results/backend.json \
  --require MySqlIntegrationTest WarehouseIntegrityIntegrationTest ChatIntegrationTest \
    RefreshRotationMySqlTest DispatchRegistrationMySqlTest VnpayMySqlTest \
    CatalogCacheRedisTest CarbonAccountingMySqlTest
python3 scripts/check-caddy-boundary.py --report test-results/caddy.json
git fetch origin '+refs/heads/*:refs/remotes/origin/*'
python3 scripts/verify-branch-integration.py
```

Kiểm thử rollback của kho dùng một kết nối DDL quản trị riêng để tạo trigger gây lỗi; tài khoản ứng dụng không cần SUPER. Không chạy các fixture trên database nghiệp vụ đang sử dụng. Thời gian khởi động, chạy suite và request local trong báo cáo không phải SLA, p95 hay chứng nhận năng lực tải.

## Những điều cần xác nhận khi vận hành thật

Chưa có tài khoản PayOS/VNPay, nhà cung cấp chữ ký số, email doanh nghiệp, Cloudinary và dữ liệu nhiên liệu/GPS thực địa để kiểm chứng tích hợp ngoài hệ thống. Cần cấu hình thông tin pháp nhân thật, domain/DNS, endpoint thu trace riêng rồi thử giao dịch và theo dõi email/trace đầu cuối trước khi đưa vào vận hành. Tài liệu [production](../deployment/production.md) hướng dẫn cấu hình; [biện pháp và giới hạn](REMEDIATION.md) mô tả ranh giới POD có thể thử lại và thẩm định chữ ký độc lập. Kết quả kiểm thử không chứng minh độ chính xác CO₂ 90–99%.
