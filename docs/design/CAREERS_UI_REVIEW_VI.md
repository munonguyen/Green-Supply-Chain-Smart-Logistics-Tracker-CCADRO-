# Cải thiện trang tuyển dụng Verdant

Trang `/careers` được chỉnh lại để ứng viên chọn vị trí, điền hồ sơ và tra cứu tiến độ dễ hơn. Phạm vi thay đổi là giao diện công khai và cách ánh xạ dữ liệu của trang này; không thêm service hoặc role.

## Các vấn đề đã sửa

- API trả `roleTitle` nhưng giao diện đọc `title`, làm tên vị trí bị trống. Trang hiện dùng tên thật từ API và lấy chi nhánh từ `activeBranches` của danh mục công khai, không gọi API quản trị chi nhánh.
- Header được thu gọn; danh sách vị trí và biểu mẫu có thứ bậc rõ ràng. Biểu mẫu chia thành thông tin cá nhân, giấy phép/chứng chỉ và kinh nghiệm/nguyện vọng. Desktop dùng hai cột nhập liệu; điện thoại dùng một cột và bộ chọn vị trí gọn.
- Màu chữ, viền, trạng thái chọn và focus thống nhất. Select được xử lý tràn nội dung trên WebKit; cỡ chữ nhập liệu trên điện thoại là 16px. Tab hỗ trợ phím mũi tên, Home và End.
- CCCD được đánh dấu bắt buộc theo API; ngày sinh bắt buộc với vị trí lái xe. Ghi chú gửi vào `resumeSummary` để được lưu thật. Kết quả tra cứu đọc được `appliedRoleCode` từ server.
- Danh mục API rỗng hiển thị trạng thái không có vị trí và khóa nút nộp. Trang không tự thay danh mục rỗng bằng dữ liệu mẫu.

## Kiểm chứng

- ESLint đạt; 304 kiểm thử frontend thuộc 67 tệp đạt; production build đạt. Build vẫn cảnh báo một số bundle lớn hơn 500 kB; thay đổi này chưa xử lý chia bundle của toàn ứng dụng.
- 69 kiểm tra trình duyệt đạt trên Chromium và WebKit ở chiều rộng 1440, 1024, 390 và 320px: tên vị trí thật, không cuộn ngang, kích thước điều khiển, trường theo vị trí, chuyển tab bằng bàn phím, tra cứu và lỗi JavaScript.
- Nộp một hồ sơ tổng hợp qua giao diện vào API đang chạy, nhận mã/PIN từ server rồi tra cứu thành công. Nhập PIN sai xóa kết quả cũ và hiển thị lỗi.
- Truy vấn trực tiếp MySQL xác nhận hồ sơ có đúng vị trí, CCCD, ngày sinh, ghi chú và trạng thái `SUBMITTED`. Không đưa thông tin xác thực hoặc dữ liệu hồ sơ vào repository.
- WebKit được kiểm tra tự động trong Cloud; đây không phải kiểm thử trực tiếp ứng dụng Safari trên máy Mac của người dùng.

## Xem giao diện

Khi kết nối SSH chuyển tiếp cổng của phiên Cloud còn hoạt động, mở `http://127.0.0.1:3000/careers` và tải lại trang. Không cần khởi động lại backend.

Ảnh chụp dùng danh mục từ API, biểu mẫu chưa điền thông tin cá nhân:

![Trang tuyển dụng trên desktop](images/careers-desktop.png)

![Trang tuyển dụng trên điện thoại](images/careers-mobile.png)
