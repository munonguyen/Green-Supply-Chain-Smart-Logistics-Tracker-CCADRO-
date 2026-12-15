# Kiểm duyệt ứng tuyển và chất lượng dịch vụ

Hệ thống có thêm vai trò trung tâm `REVIEWER` (Kiểm duyệt & chất lượng). Vẫn giữ các microservice hiện có; nghiệp vụ sử dụng Identity và Asset, không thêm service mới.

## Quyền

Admin tạo hoặc chuyển tài khoản sang REVIEWER trong màn hình quản lý tài khoản. Tài khoản này đăng nhập vào `/review`, gồm hai mục:

| Mục | Thao tác |
|---|---|
| Hồ sơ ứng tuyển | Xem, lọc, cập nhật vòng đánh giá, từ chối hoặc tiếp nhận ứng viên đủ điều kiện theo quy trình hiện có |
| Đánh giá chất lượng tài xế | Xem đánh giá khách hàng, ghi biện pháp, cập nhật kết quả và đóng xử lý |

Reviewer được đọc danh mục chi nhánh phục vụ tiếp nhận nhân sự; không được quản lý tài khoản/role, điều phối vận đơn, thanh toán hoặc carbon. Tiếp nhận ứng viên dùng endpoint chuyên biệt hiện có, không cấp quyền truy cập API quản trị tài khoản cho Reviewer. ADMIN vẫn có quyền xử lý cả hai mục. Khách hàng, tài xế và điều hành không được ghi biện pháp xử lý chất lượng.

`REVIEWER` không nằm trong danh mục tự ứng tuyển công khai. Chỉ Admin cấp role này. Các profile cũ vẫn được kiểm tra theo chính sách tương thích hiện có.

## Luồng đánh giá

1. Khách gửi điểm 1–5 và nhận xét từ màn hình tài xế. Giao diện chờ server xác nhận trước khi báo thành công; lỗi mạng/API không tạo đánh giá giả trong phiên thật.
2. Asset lưu điểm, nội dung, tài khoản gửi và trạng thái `OPEN`. Điểm trung bình tài xế được tính từ các đánh giá đã lưu, với khóa hàng tài xế để tránh ghi đè khi gửi đồng thời.
3. Reviewer chọn đánh giá, xác minh thông tin và ghi biện pháp để chuyển sang `IN_PROGRESS`. Các gợi ý liên hệ khách hàng, đối chiếu chuyến hoặc hướng dẫn lại tài xế chỉ là mẫu cho người xử lý chỉnh sửa.
4. Sau khi thực hiện biện pháp, Reviewer ghi kết quả phản hồi cho khách và chuyển sang `RESOLVED`. Không được đóng trực tiếp từ OPEN hoặc thiếu kết quả. Hồ sơ đã đóng không thể chỉnh sửa qua luồng này.
5. Khách xem trạng thái và phản hồi khi tải lại thông tin tài xế. Nội dung biện pháp nội bộ và người xử lý không được đưa vào DTO đánh giá của khách.

Đánh giá thấp được đánh dấu cần ưu tiên xác minh. Hệ thống không tự phạt tài xế, tự bồi thường hoặc tự xác nhận rằng biện pháp ngoài phần mềm đã được thực hiện. Mã vận đơn trong đánh giá là dữ liệu khai báo, chưa phải bằng chứng giao hàng được xác minh.

## Dữ liệu và đồng thời

Migration mới: `backend/db/mysql/V016__reviewer_and_quality_followup.sql`. Áp dụng sau V015 theo trình tự migration của dự án; không chạy lại thủ công khi đã áp dụng.

- `driver_review` giữ nguyên điểm sao và nội dung khách gửi, bổ sung người gửi, trạng thái, biện pháp, phản hồi, người/thời điểm xử lý và `version`.
- Cập nhật dùng `WHERE id=? AND version=?`. Hai người cùng xử lý một phiên bản: một người lưu được, người còn lại nhận HTTP 409 và phải tải/chọn lại trước khi lưu.
- Cập nhật và thêm `quality_review_actions` cùng transaction; nhật ký giữ người xử lý và chuyển trạng thái. Luồng xử lý không cập nhật/xóa nhật ký cũ.
- Danh sách phân trang tối đa 100 dòng, mặc định 20; có index trạng thái/thời gian. Tìm kiếm được truyền bằng tham số SQL, không nối trực tiếp dữ liệu nhập vào câu truy vấn.
- Các thao tác sửa/tiếp nhận cùng hồ sơ ứng tuyển dùng khóa hàng trong transaction để tránh cấp tài khoản hai lần từ một hồ sơ.

## Kiểm chứng

Frontend có kiểm thử danh mục năm role, nhận diện tài khoản thật, điều hướng Reviewer, tiếp nhận/đóng phản hồi, trường kết quả bắt buộc và lỗi xung đột. Backend có kiểm thử quyền ở Gateway và controller, cấp role trung tâm và ba kiểm thử MySQL thật: quy trình/trạng thái/nhật ký, hai yêu cầu đồng thời và giới hạn truy vấn.

Lượt kiểm chứng ban đầu: ESLint, 308 kiểm thử frontend trong 68 tệp và production build đạt. Các bộ kiểm thử Identity, Asset và Gateway đạt; các ca tích hợp tùy môi trường có ca bỏ qua. Riêng ba ca MySQL chất lượng đã được bật và chạy đủ trên MySQL thật. Build frontend vẫn có cảnh báo bundle lớn hơn 500 kB của ứng dụng hiện có.

Không coi các kiểm thử này là bằng chứng độ chính xác CO₂, kiểm chứng năng lực ứng viên ngoài thực tế hoặc tải lớn của toàn hệ thống.

Lần kiểm tra Cloud ngày 14/12/2026 có 30 kiểm tra API/giao diện/MySQL thật đạt: cấp tài khoản REVIEWER qua Admin, đăng nhập, chặn quyền ngoài phạm vi, duyệt một hồ sơ thật, ghi phản hồi chất lượng, kiểm tra xung đột và dữ liệu gốc. Thêm 18 kiểm tra bố cục trên Chromium/WebKit ở 1440, 390 và 320px đạt. WebKit trong Cloud không phải kiểm thử trực tiếp Safari trên máy Mac. Bằng chứng tổng hợp nằm trong `evidence/reviewer-live.json` và `evidence/reviewer-viewports.json`; các hồ sơ/đánh giá sử dụng dữ liệu tổng hợp.

Bảy kiểm tra tiếp nhận nhân sự trên API/MySQL thật cũng đạt: Reviewer chuyển hồ sơ qua vòng phỏng vấn và thẩm định, hai yêu cầu phê duyệt đồng thời chỉ có một yêu cầu thành công, DB có đúng một User và một StaffProfile, ghi đúng người phê duyệt và bắt buộc đổi mật khẩu. Kết quả đồng bộ tài xế là `SYNCED_TO_ASSET_SERVICE`. Xem `evidence/reviewer-onboarding.json`.

## Giao diện

Reviewer hiện dùng cùng console nội bộ (sidebar, header, theme sáng/tối và các control dùng chung). Menu vẫn giới hạn đúng quyền kiểm duyệt. Xem [chi tiết đồng bộ và bằng chứng mới](../design/REVIEWER_CONSOLE_STYLE_VI.md).

![Xử lý đánh giá trên desktop](../design/images/reviewer-console-light.png)

![Xử lý đánh giá trên điện thoại](../design/images/reviewer-console-mobile.png)
