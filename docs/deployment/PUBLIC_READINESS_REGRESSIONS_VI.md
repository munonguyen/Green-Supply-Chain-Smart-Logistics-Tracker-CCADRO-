# Sửa các lỗi phát hiện trong nghiệm thu public

Nhánh `refactor/all-services-annotation-security`, đặt trên draft PR #18. Bản sửa giữ 11 service nghiệp vụ, Gateway/Eureka, MySQL và năm role; không gửi SMS/email thật hoặc tự mở domain.

## Phiên khởi tạo và mật khẩu

- Người có `mustChangePassword=true` chỉ nhận scope `PASSWORD_CHANGE_REQUIRED` trong JWT và introspection. Introspection đọc trạng thái hiện tại của tài khoản từ DB; không dựa riêng vào cờ mà trình duyệt gửi hoặc token cũ.
- Gateway và Identity chỉ cho phiên này GET hồ sơ cá nhân, POST đổi mật khẩu, logout và logout-all. Login/refresh dùng cơ chế hiện có; refresh tiếp tục tạo phiên bị giới hạn. Shared authentication filter chặn scope này ở các business service, kể cả endpoint chỉ yêu cầu `isAuthenticated()`.
- Sau đổi mật khẩu, hệ thống thu hồi toàn bộ phiên cũ. Người dùng đăng nhập lại để nhận quyền nghiệp vụ bình thường. Giao diện thay màn hình nghiệp vụ bằng form thiết lập mật khẩu; tải lại trang vẫn giữ trạng thái qua `/users/me`.
- Password validator dùng chung cho đăng ký, cấp tài khoản, cấp Hub, reset và đổi mật khẩu: ít nhất 12 code point, tối đa 72 byte UTF-8 để phù hợp BCrypt, không tự cắt chuỗi. Đăng nhập vẫn xác minh credential hiện có; không áp policy chọn mật khẩu mới lên form login làm khóa tài khoản cũ.
- Mật khẩu onboarding không còn suy từ PIN tra cứu. Người duyệt có thể nhập mật khẩu đáp ứng policy hoặc để trống để server tạo ngẫu nhiên. Response onboarding có credential một lần cho người duyệt bàn giao riêng; không có API tra cứu lại và không ghi credential vào `toString`, audit log hoặc storage frontend của chế độ live. Response này cần được xử lý như dữ liệu nhạy cảm.
- Các tài khoản cũ có mật khẩu yếu cần được quản trị viên yêu cầu thay theo kế hoạch; migration không tự đặt lại toàn bộ mật khẩu.

## MySQL và đơn ứng tuyển

Migration mới: `backend/db/mysql/V018__public_account_and_feedback_integrity.sql`. Không chỉnh V001–V017 đã phát hành.

Hai generated column chuẩn hóa email/CCCD chỉ có giá trị khi hồ sơ đang mở; hồ sơ APPROVED_ONBOARDED/REJECTED/WITHDRAWN có giá trị NULL. Unique constraint bảo vệ quy tắc ở DB khi nhiều request cùng gửi. Lỗi unique được chuyển thành phản hồi nghiệp vụ; không chỉ kiểm tra tồn tại bằng một SELECT trước INSERT.

Nếu dữ liệu cũ đã có nhiều hồ sơ đang mở cho cùng email hoặc CCCD, migration **dừng trước ALTER**, không tự xóa hồ sơ, chọn người thắng hoặc đóng đơn thay người duyệt. Cần đối soát dưới quyền vận hành, ghi bằng chứng quyết định và làm theo quy trình xử lý Flyway failed migration; không bật baseline/clean hoặc repair tự động để bỏ qua lỗi.

Kiểm tra trước bằng tài khoản vận hành phù hợp, không xuất hồ sơ ứng viên ra nơi công khai:

```sql
SELECT LOWER(TRIM(email)) AS candidate, COUNT(*) AS open_count
FROM job_applications
WHERE application_status NOT IN ('APPROVED_ONBOARDED','REJECTED','WITHDRAWN')
GROUP BY LOWER(TRIM(email)) HAVING COUNT(*) > 1;

SELECT LOWER(TRIM(national_id)) AS candidate, COUNT(*) AS open_count
FROM job_applications
WHERE application_status NOT IN ('APPROVED_ONBOARDED','REJECTED','WITHDRAWN')
GROUP BY LOWER(TRIM(national_id)) HAVING COUNT(*) > 1;
```

Sau khi đóng hồ sơ không tạo user, ứng viên có thể nộp lại theo policy hiện tại. Khi đã onboard, kiểm tra email đã có user vẫn được giữ.

## Đánh giá tài xế

- Form phải chọn `tripId` từ danh sách chuyến đã DELIVERED/COMPLETED của đúng tài xế và doanh nghiệp gắn với tài khoản hiện tại. Danh sách tối đa 100 chuyến chưa được tài khoản này đánh giá.
- Server kiểm tra quan hệ user → customer → shipment → trip → driver và trạng thái chuyến/vận đơn; `shipmentCode` lưu từ DB. Không dùng mã vận đơn tự khai để thay quan hệ này.
- Chỉ CUSTOMER được gửi phản hồi. Reviewer/Admin xử lý phản hồi theo luồng tiếp nhận → giải quyết có version và audit hiện hành.
- Quy tắc: một đánh giá cho mỗi **tài khoản khách hàng/chuyến**. Unique `(trip_id, submitted_by)` là lớp bảo vệ cuối. Khóa hàng driver giữ việc tính lại điểm và retry đồng thời nhất quán.
- Gửi lại cùng nội dung trả ID đã có, không tăng số lượt chấm. Gửi khác nội dung cho cùng chuyến trả 409; chưa có nghiệp vụ tự sửa đánh giá đã gửi.
- V018 thêm `trip_id` nullable để giữ nguyên hồ sơ cũ. Không tự đoán chuyến, xóa review hoặc tính lại lịch sử chưa đối soát. Review cũ thiếu liên kết phải được rà soát trước khi coi điểm lịch sử là đã xác minh; bản sửa này bảo vệ các lượt gửi mới.
- Backend mới từ chối form cũ không có `tripId`; cần phát hành frontend cùng release và yêu cầu đóng tab frontend cũ. Assets có hash, HTML không cache theo cấu hình hiện có.

## Kiểm thử và phạm vi phát hành

- Backend có test policy mật khẩu/UTF-8, DTO dùng chung, allowlist phiên tạm và shared filter không cho lẫn quyền ADMIN để vượt bước thiết lập.
- Frontend có test chặn màn hình nghiệp vụ, lỗi đổi mật khẩu, xác nhận mật khẩu và không gửi đánh giá khi không có chuyến đủ điều kiện.
- `scripts/public-release-regressions.py` được gọi từ `verify-simple-carbon.py --business-guards`, chạy thật qua Gateway, Identity/Asset và MySQL: gửi ứng tuyển đồng thời, onboarding, phiên tạm/refresh, đổi mật khẩu và thu hồi token, quyền trước/sau đổi, kiểm tra quan hệ chuyến, retry đánh giá đồng thời và audit reviewer.
- Bộ nghiệm thu dùng tài khoản/schema tổng hợp, routing fixture và provider test. Các kiểm tra không thay nghiệm thu merchant PayOS, routing thật, DNS/TLS/renewal, firewall, backup offsite/restore hoặc tải trên máy đích.
- Cấu hình domain hiện tại vẫn là pilot routing mock, không HA. Cần hoàn thành các điều kiện triển khai đã nêu trong `infra/domain/README_VI.md` trước khi đưa nghiệp vụ thật lên Internet. CO₂ vẫn là ước tính TTW từ diesel khai báo.

Rollback chỉ đổi ứng dụng theo tương thích schema; không down migration hoặc xóa volume. V018 giữ dữ liệu cũ và thêm ràng buộc/cột, nên phải đối soát nếu quay lại ứng dụng cũ còn cho phép gửi review không có chuyến; không mở public lại luồng cũ để bỏ qua guard.
