# Phạm vi MVP cho một intern, giữ microservices

Mục tiêu: một quy trình vận tải nhỏ có thể hiểu, sửa và giải thích toàn bộ.

## Luồng chính

Khách tạo đơn → điều phối gán xe/tài xế → bắt đầu → giao hàng → kết thúc cả chu kỳ → khai nhiên liệu → điều phối duyệt → xem CO₂ TTW tham khảo.

## Giữ lại

- Ba vai trò cố định; khách chỉ thấy đơn của mình, tài xế chỉ thao tác chuyến được giao.
- Xe tải diesel, hàng khô, một đơn/một chuyến; điều phối thủ công và kiểm tra sức chở.
- Không gán một xe hoặc tài xế cho hai chuyến đang mở.
- Giao hàng tách khỏi kết thúc chu kỳ, có đoạn rỗng sau giao.
- Cân bằng bồn đầu + nạp − cuối − tháo; người khác duyệt.
- CO₂ TTW tham khảo có hệ số, nguồn và phiên bản. Không gọi là CO₂e WTW hoặc chứng nhận ISO.
- Báo cáo chỉ dùng bản mới nhất được duyệt; sửa nguồn thì duyệt lại.

## Ba service

| Service | Trách nhiệm |
|---|---|
| Auth/Gateway | Đăng nhập, tài khoản, đầu vào API và giao diện |
| Logistics | Xe, đơn, phân công, trạng thái chuyến |
| Carbon | Nhiên liệu, duyệt và CO₂ TTW tham khảo |

Giao tiếp HTTP, mỗi service có schema và tài khoản MySQL riêng. `common` chỉ là thư viện DTO/bảo mật, không chứa entity nghiệp vụ dùng chung. Dùng địa chỉ cấu hình sẵn và Docker DNS.

## Để sau

Pareto, tự đổi tuyến, GPS trực tiếp, IoT, hợp đồng/thanh toán, kho/hub/shipper, chat, tuyển dụng, xe điện, phân bổ nhiều đơn, quyền động, hash/replay, Kafka, Redis, Eureka, HA/DR và Kubernetes.

Đây là nhánh thay thế riêng, chưa merge. Bản đầy đủ và các PR trước vẫn giữ nguyên. Microservices là yêu cầu bắt buộc được giữ; phạm vi nghiệp vụ được thu nhỏ.
