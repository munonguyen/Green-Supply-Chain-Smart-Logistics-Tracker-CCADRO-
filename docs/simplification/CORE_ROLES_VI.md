# Thu gọn vai trò, giữ kiến trúc microservices

Yêu cầu đã điều chỉnh: giữ các service chính, giảm nghiệp vụ và số vai trò phải triển khai/demo. Bản viết lại chỉ còn ba service trong PR #4 thu gọn quá mức; nhánh `simplify/core-roles-keep-services` quay lại cấu trúc đầy đủ, dựa trên nhánh Gateway đã kiểm tra. Không đưa luồng carbon ledger production của PR #3 vào thay đổi này.

## Giữ cấu trúc hiện có

Giữ nguyên các module Maven, ứng dụng Spring Boot, cấu hình triển khai, dữ liệu và hợp đồng API giữa service:

| Service | Trách nhiệm |
|---|---|
| Identity | Tài khoản, xác thực, quyền |
| API Gateway | Cửa vào API và kiểm tra quyền |
| Asset | Xe, tài xế và dữ liệu tài sản |
| Shipment | Vận đơn và điều phối |
| Routing | Lộ trình, quãng đường |
| Tracking | Chuyến xe, trạng thái, bàn giao |
| Carbon | Tính và báo cáo phát thải |
| Incident | Sự cố vận hành |
| Notification | Thông báo |
| Eureka | Đăng ký service |

Payment, Hub/Shipper và Chat cũng được giữ nguyên mã nguồn/module. Giữ một service không có nghĩa phải làm hết mọi nghiệp vụ của nó trong bài intern. Các thư viện `database-core`, `energy-core`, `pagination-core`, `observability-core` không phải service chạy riêng.

## Năm vai trò cho tài khoản trung tâm

| Vai trò | Việc chính trong bài demo |
|---|---|
| ADMIN | Cấp, khóa tài khoản; chọn một vai trò; dữ liệu danh mục |
| OPERATOR | Điều phối, quản lý xe/chuyến, xem tracking, xử lý sự cố đơn giản, xem carbon |
| REVIEWER | Kiểm duyệt hồ sơ ứng tuyển và xử lý đánh giá chất lượng; xem [quy trình](REVIEWER_WORKFLOW_VI.md) |
| DRIVER | Xem chuyến được giao, cập nhật trạng thái, giao hàng, khai dữ liệu chuyến |
| CUSTOMER | Tạo và xem đơn của mình, trạng thái giao, kết quả CO₂ được phép xem |

Chọn trực tiếp một mã vai trò. Không thêm dropdown profile chuyên biệt phía sau nhóm “Điều hành”. Tạo/cập nhật tài khoản trung tâm qua `/api/v1/users` chỉ nhận một trong năm mã trên. Mặc định khi không gửi role là CUSTOMER. Danh mục `/roles` chỉ trả về năm vai trò có sẵn trong DB; không tự bịa một vai trò nếu migration/seed thiếu. POST/DELETE danh mục role bị từ chối để không ghi đè quyền của vai trò cố định.

Không gộp cả quyền quản trị tài khoản vào OPERATOR. Khách vẫn bị giới hạn theo chủ đơn; tài xế vẫn bị giới hạn theo chuyến. Quyền ở các API nghiệp vụ vẫn được kiểm tra trên máy chủ.

## Tài khoản và luồng cũ

- Các mã DISPATCHER, SAFETY_MANAGER, ESG_AUDITOR, HUB_MANAGER, HUB_AUDITOR, HUB_SHIPPER, SHIPPER vẫn được đọc/kiểm tra theo chính sách cũ để không tự mở rộng quyền người dùng đang tồn tại.
- Sửa email, số điện thoại không tự chuyển auditor thành OPERATOR. Admin phải chọn và lưu vai trò mới; máy chủ thu hồi các phiên khi đổi role.
- Màn hình tài khoản cho biết role cũ, không đưa nó thành lựa chọn cấp mới. API cấp tài khoản trung tâm cũng từ chối mã cũ dù client tự gửi.
- Hub/last-mile vẫn có phạm vi hub/shipper riêng. Những API tuyển dụng, cấp tài khoản hub và hồ sơ chuyên môn cũ chưa được viết lại trong thay đổi này; chúng không nằm trong kịch bản năm vai trò trung tâm. Không gọi việc lọc danh mục trung tâm là đã xóa mọi role cũ khỏi toàn hệ thống.
- Không có migration xóa/đổi vai trò hay dữ liệu cũ. Các script reset tài khoản thử chỉ chọn các tài khoản core gốc và vẫn yêu cầu opt-in môi trường development/test; không chạy chúng lên dữ liệu vận hành.

## Phạm vi bài intern

Demo luồng: khách tạo đơn → điều hành chọn xe/tài xế/lộ trình → tài xế chạy và cập nhật chuyến → giao hàng/kết thúc → xem ước tính carbon và báo cáo.

Các nghiệp vụ nâng cao như phân quyền động, hồ sơ HSE/ESG riêng, tuyển dụng nhiều bước, tổ chức hub nhiều cấp, payment settlement, tối ưu nhiều mục tiêu và đo IoT để ngoài mục tiêu nghiệm thu intern. Thay đổi này thu gọn cấp quyền tài khoản trung tâm; chưa xóa hoặc tắt toàn bộ các nghiệp vụ nâng cao trong mã cũ.

Carbon tiếp tục là một service riêng. Nhãn và phương pháp phải theo dữ liệu thực sự có: dữ liệu khai báo là ước tính; không tuyên bố đo CO₂e chính xác, WTW hay đạt ISO/GLEC từ riêng kiểm thử phần mềm. Phần sửa carbon tiếp theo dùng ước tính diesel từ nhiên liệu khai báo; xem [quy trình mới](SIMPLE_CARBON_FIXES_VI.md).

## Kiểm tra

```bash
mvn -B -f backend/pom.xml -pl identity-service,api-gateway -am verify
npm --prefix frontend ci
npm --prefix frontend run lint
npm --prefix frontend test
npm --prefix frontend run build
```

Test hồi quy kiểm tra năm mã cấp mới, từ chối profile cũ và đa role qua service phía sau API, tài khoản cũ không tự tăng quyền, đổi role thu hồi phiên, danh mục role không bị ghi đè/xóa, UI chỉ có một dropdown và chỉ lưu chuyển đổi khi Admin chọn rõ. CI `Core roles, preserved services` chạy các phần bị ảnh hưởng, có Redis thật cho kiểm tra Gateway; các fixture MySQL yêu cầu opt-in có thể bỏ qua. Đây không phải lượt kiểm tra lại toàn bộ stack hoặc độ chính xác CO₂.
