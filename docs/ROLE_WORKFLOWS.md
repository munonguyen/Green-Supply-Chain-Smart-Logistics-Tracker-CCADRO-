# Vai trò của bản intern

Giữ các service chính của hệ thống. Cấp tài khoản trung tâm bằng một trong bốn vai trò thực tế; không yêu cầu chọn thêm profile chuyên môn.

| Vai trò | Trách nhiệm chính |
|---|---|
| ADMIN | Tài khoản, vai trò cố định, dữ liệu danh mục |
| OPERATOR | Xe, điều phối, chuyến, theo dõi, sự cố và carbon |
| DRIVER | Chuyến được giao, cập nhật trạng thái và bàn giao |
| CUSTOMER | Tạo/xem đơn và kết quả thuộc doanh nghiệp mình |

Luồng demo: khách tạo đơn → điều hành chọn xe/tài xế/lộ trình → tài xế vận chuyển và giao hàng → điều hành xem kết quả carbon → khách theo dõi đơn của mình.

`GET /api/v1/roles` chỉ trả các vai trò core có trong DB. `GET /api/v1/roles/business` giữ dạng phản hồi theo nhóm, mỗi nhóm chỉ có một lựa chọn. API tài khoản trung tâm từ chối cấp mới/đổi sang profile chuyên biệt hoặc nhiều role. POST/DELETE danh mục role bị từ chối. Đổi vai trò vẫn thu hồi phiên.

Tài khoản cũ và phạm vi hub/shipper vẫn giữ chính sách đã có. Không tự chuyển tài khoản kiểm toán chỉ đọc thành OPERATOR có quyền ghi. Các luồng cấp tài khoản hub và tuyển dụng nâng cao còn mã tương thích riêng, nằm ngoài kịch bản trung tâm này.

- [Phạm vi cụ thể, các service giữ lại, giới hạn và kiểm thử](simplification/CORE_ROLES_VI.md)
- [Tài liệu và kết quả QA của bản nhiều profile trước đây](reference/ROLE_WORKFLOWS_BEFORE_CORE_ROLES.md)

`scripts/verify-role-test-accounts.py` nay kiểm tra bốn tài khoản core qua Gateway thử cục bộ. Script reset tài khoản thử chỉ chạy khi opt-in development/test. Không dùng script reset lên dữ liệu vận hành.
