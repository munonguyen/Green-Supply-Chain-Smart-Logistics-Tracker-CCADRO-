# Chốt kiểm tra nghiệp vụ và cách vận hành

Phạm vi: sửa các lỗi từ audit trên nhánh nền `fix/kafka-relays-and-design-system` (`7693e74`). Giữ 11 service nghiệp vụ, Gateway, Eureka, MySQL và 4 vai trò ADMIN / OPERATOR / DRIVER / CUSTOMER. Không thêm vai trò hay service.

## Những thay đổi cần hiểu khi demo

| Nhóm | Quy tắc sau sửa | Kiểm chứng |
|---|---|---|
| GPS / xuất phát | GPS có hoặc không có event ID đều phải đúng xe/tuyến và chuyến đã xuất phát. Chỉ `/start` chuyển SCHEDULED sang EN_ROUTE sau kiểm tra người lái và checklist. | API + MySQL; gói thiếu ID; đơn/chuyến không đổi khi bị từ chối |
| Quyền tài xế | Chỉ đổi AVAILABLE ↔ INACTIVE cho chính mình khi không giữ chuyến. Báo cáo, danh sách sự cố và phân trang giới hạn theo tài xế thực trong IAM. Người duyệt lấy từ actor tin cậy. | Truy cập chéo tài xế bị 403, không có bản ghi mới |
| Cảnh báo nội bộ | Gateway ẩn `/notifications/dispatch`. Gọi trực tiếp cần token nội bộ; cả HTTP fallback của outbox cũng gửi token. | Không token 403, có token nhận và chống trùng event |
| Xóa / bảo dưỡng | Không xóa chuyến đang chạy hoặc vận đơn có lệnh/chuyến giữ nguồn lực. Vận đơn chưa điều phối và bản ghi kết thúc vẫn có thể xóa mềm. Hoàn tất sửa chữa chỉ mở xe nếu không còn việc sửa/chuyến giữ xe. | Hai phiếu sửa, lặp nghiệm thu, chuyến SCHEDULED; kiểm tra trạng thái SQL |
| Net-30 | Không xóa hóa đơn còn nợ hoặc tự khôi phục nợ cũ đã ẩn. Hóa đơn mới lưu ID MSA gốc; thanh toán hoàn hạn mức về đúng MSA kể cả đã hết hạn. | Tổng dư nợ không đổi sau yêu cầu bị chặn; thanh toán không tác động MSA mới |
| Công ty / SQL | Mã doanh nghiệp đã dùng làm định danh khách không được đổi; vẫn sửa tên/liên hệ. SQL duyệt onboarding dùng REGEXP_REPLACE đúng cú pháp MySQL. | Có công ty sẵn trong DB vẫn duyệt được; lịch sử vận đơn còn truy cập được |
| Điều phối / chọn tuyến | Claim có thời hạn và token chặn worker cũ. ADMIN đối soát lệnh gián đoạn rồi gửi lại đúng mã. Chọn tuyến khóa theo vận đơn, giữ ràng buộc phiên bản duy nhất. | Mô phỏng trạng thái DB sau commit bị gián đoạn; khôi phục không tạo chuyến thứ hai; 4 yêu cầu tuyến đồng thời |

## Migration V015 và dữ liệu cũ

Chạy `backend/db/mysql/V015__business_workflow_guards.sql` **trước** khi khởi động mã mới; quy trình setup/CI áp dụng toàn bộ V001–V015 theo thứ tự. Migration thêm `payment_transactions.credit_contract_id`, claim của saga và bảng audit phục hồi. Không xóa bảng hoặc tự suy diễn dữ liệu cũ.

Hóa đơn Net-30 cũ thiếu `credit_contract_id` trả 409 khi thanh toán/hủy nợ; cần đối chiếu chứng từ MSA gốc và số dư trước khi người quản trị dữ liệu cập nhật liên kết trong một giao dịch được lưu bằng chứng. Không chọn MSA mới nhất để bù dữ liệu. Hóa đơn cũ đã bị ẩn cũng cần đối soát cả số dư lẫn trạng thái ẩn; không bấm restore để cộng/trừ hạn mức. API không có chức năng tự sửa lịch sử tài chính thiếu căn cứ.

## Phục hồi lệnh điều phối bị gián đoạn

1. OPERATOR ghi lại **dispatchCode gốc**, xe, tài xế, tuyến và phản hồi lỗi. Giữ xe/tài xế đã dự trữ; không tạo mã mới để thử lại.
2. ADMIN đối chiếu dữ liệu thực và trạng thái chuyến. Chỉ claim STARTED quá hạn (120 giây, có gia hạn ở bước tạo chuyến), hoặc RECOVERY_REQUIRED mới được xử lý. Không khẳng định “quá hạn” đồng nghĩa worker đã chết; token mới sẽ chặn worker cũ ghi kết quả.
3. Với JWT ADMIN, gọi `POST /api/v1/shipments/dispatch/{dispatchCode}/recover` qua Gateway, body:

   ```json
   {"evidenceReference":"Biên bản đối soát lệnh gốc, xe, tài xế, tuyến và chuyến số ..."}
   ```

4. Nếu có chuyến cũ đã bị ẩn, không khớp xe/tài xế/tuyến hoặc đã chuyển sang chạy, API trả 409 để xử lý thủ công; không tự giải phóng nguồn lực. Yêu cầu thành công ghi actor, lý do, saga và chuyến đã quan sát vào `dispatch_recovery_audit` cùng giao dịch.
5. OPERATOR gửi lại `POST /api/v1/shipments/dispatch` với **cùng dispatchCode và phân công gốc**. Tracking trả lại chuyến SCHEDULED đã tạo nếu có; không sửa phân công của chuyến hiện hữu.

Endpoint này là công cụ vận hành cho ADMIN; chưa có màn hình phục hồi riêng. Trạng thái “mất tiến trình” trong acceptance test được tạo bằng SQL trên DB thử nghiệm riêng, không phải thử kill tiến trình production.

## Chạy kiểm thử

```bash
# CI thiết lập MySQL/Redis và các biến opt-in SQL/Kafka; xem .github/workflows/core-roles.yml
mvn -B -f backend/pom.xml verify
python scripts/verify-simple-carbon.py --business-guards
```

Runner thứ hai dùng 11 JVM nghiệp vụ + Gateway, JWT IAM thật, MySQL/Redis thật trong môi trường thử; OSRM trả đường từ fixture. Runner chờ readiness của DB. Khi pool trả 503, test chỉ cho gửi lại tối đa 3 lần nếu có `Retry-After` hợp lệ, giữ nguyên payload/Idempotency-Key; 500 hoặc hết lượt vẫn thất bại. Số lượt và trạng thái đầu/cuối được lưu trong bằng chứng. Các chỗ chèn SQL đều là tạo dữ liệu synthetic, trạng thái crash hoặc lịch sử cũ có chủ đích. Báo cáo nằm tại `docs/simplification/evidence/simple-carbon.json`. Exception/khởi động thiếu service không được tính là nghiệm thu thành công.

CO₂ tiếp tục là **ước tính TTW CO₂ từ diesel tiêu thụ khai báo**, có hệ số và phiên bản. Thiếu WTT/khí khác không công bố WTW CO₂e. Những sửa này không xác nhận độ chính xác hiện trường, tải production hay HA Kafka.
