# Kế hoạch xử lý các điểm chặn public

Nền: PR #15 (`c7c4942`). Giữ 11 service, MySQL và năm role; không thêm sharding/HA khi chưa cần. Không đổi DNS hoặc chạy vào máy production chưa được chỉ định.

1. **Cookie-only trước:** refresh credential chỉ ở cookie HttpOnly; JSON không chứa token này, refresh/logout bỏ giá trị refresh trong body. Frontend xóa giá trị cũ, không đọc/ghi/truyền refresh secret qua storage/event. Giữ single-flight và khóa giữa tab; trình duyệt không có Web Locks phải đăng nhập lại thay vì tự xoay không an toàn. Login và logout dùng cùng khóa. Backend dọn phiên cũ khi login; client không logout nhầm cookie mới. Lỗi mạng logout không báo thành công.
2. **Nội dung public:** xác định đây là MVP/demo, đánh dấu số liệu minh họa và bỏ khẳng định đã cấp chứng nhận/đo CO₂e WTW đã kiểm toán. Không đổi dữ liệu nghiệp vụ thật thành demo.
3. **Dependency:** nâng các dependency có cảnh báo lên phiên bản đã vá, di chuyển cấu hình khi cần; không dùng --force/--legacy-peer-deps để bỏ qua xung đột. Kiểm tra lại lint/test/build và npm audit, phân biệt mã runtime với công cụ build.
4. **Triển khai:** cung cấp cấu hình đầy đủ một máy cho web + Gateway/Eureka + 11 service và MySQL/Redis/Kafka; ingress HTTPS cùng origin, cổng nội bộ private, bí mật riêng, migration có kiểm soát và bootstrap không dùng tài khoản test. Có preflight, backup mã hóa/restore vào vùng mới, log rotation, healthcheck và rollback. Không gọi một máy là HA.
5. **Nghiệm thu:** toàn bộ backend và frontend, SQL/nghiệp vụ, cookie HTTPS, nhiều tab, chuyển tài khoản, logout lỗi mạng, Origin sai, refresh reuse, bảo toàn phân quyền; smoke deployment và restore. Bằng chứng cũ giữ nguyên, kết quả mới gắn đúng commit/cấu hình. Chỉ còn DNS/TLS/firewall và các tích hợp thực phải xác minh ở máy đích sau khi có thông tin.

Commit theo nhóm session, nội dung/dependency, deployment và bằng chứng. Không merge hoặc sửa ngày/lịch sử commit cũ.
