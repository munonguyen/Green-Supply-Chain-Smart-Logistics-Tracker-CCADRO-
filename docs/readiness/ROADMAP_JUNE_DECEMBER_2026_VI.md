# Lộ trình tham chiếu tháng 6–12/2026

Lập ngày **12/12/2026** theo yêu cầu sắp xếp dự án từ tháng 6. **Đây là lộ trình tham chiếu, không phải nhật ký các tháng đã làm, không thay đổi ngày Git và không chứng minh khối lượng công việc thực tế của từng tháng.** Kết quả đã có phải dẫn tới commit/CI thực tế; mục chưa có bằng chứng giữ trạng thái dự kiến/chưa nghiệm thu.

Mục tiêu: intern có thể tự giải thích CRUD, phân quyền, SQL transaction, vòng đời chuyến và công thức CO₂; giữ các service chính, tránh mở rộng thành hệ thống production đầy đủ.

| Tháng | Tuần 1 | Tuần 2 | Tuần 3 | Tuần 4 / điều kiện kết thúc |
|---|---|---|---|---|
| **6 — Khởi tạo** | Viết phạm vi MVP, sơ đồ 4 vai trò, dữ liệu nào nhập/tính | Git, React/Vite, Maven, khung các service và Gateway | MySQL/Redis/Compose, migration, `.env.example`, secret local | Cài từ clone mới, tạo Admin riêng, start/stop đúng process; README chạy được |
| **7 — Danh tính và tài sản** | Login/logout, ADMIN/OPERATOR/DRIVER/CUSTOMER | CRUD xe/tài xế, khóa trùng biển số/mã | Hồ sơ tài xế, sức chở, checklist | Kiểm tra 401/403, thao tác đúng chủ dữ liệu, xe không đủ điều kiện bị chặn |
| **8 — Vận đơn và điều phối** | CRUD vận đơn, địa chỉ/khối lượng/tọa độ | Request chống trùng và rollback SQL | Routing adapter, chọn phiên bản tuyến | Phân công xe/tài xế, chống gán trùng/quá tải; demo khách → điều hành |
| **9 — Vòng đời chuyến** | SCHEDULED → EN_ROUTE, checklist bắt buộc | GPS giả lập có auth, mất kết nối phải báo lỗi | ePOD → DELIVERED, ghi nhận người nhận | Kết thúc cả chu kỳ → COMPLETED, trả nguồn lực, tách GPS/km khai; retry không đóng hai lần |
| **10 — CO₂ và báo cáo** | Giải thích lít tiêu thụ khác lít mua, chọn hệ số có nguồn | Tính diesel TTW, validation km/rỗng/nhiên liệu | Lưu phiên bản, không cộng trùng; thiếu căn cứ thì chưa tính | Báo cáo tháng UTC, theo chủ đơn; kiểm tra tính lại/đồng thời; ghi rõ chưa phải WTW hay đo thực địa |
| **11 — Tích hợp module phụ** | Chat SQL, quyền thành viên và retry | Container/kho/hub theo phạm vi đã chọn | Thanh toán sandbox/hợp đồng/notification, tách khỏi tạo đơn | Chỉ công bố các module có E2E tương ứng; provider/email/broker thật chưa thử thì ghi chưa nghiệm thu |
| **12 — Ổn định và bàn giao** | Rà luồng DB, quyền, trạng thái và fallback giao diện | Setup sạch, regression, sửa lỗi; thống nhất tài liệu | Chia commit theo mục đích, review PR, chuẩn bị dữ liệu demo | Chạy demo trọn vòng, ghi bằng chứng/giới hạn, tài liệu SQL và hướng phát triển tiếp |

## Quy tắc thực hiện và commit

- Mỗi task nên đi hết dữ liệu đầu vào → validation → SQL → API → giao diện → một kiểm tra có ý nghĩa. Không chia một thay đổi đến mức từng commit làm hệ thống không chạy.
- Có thể dùng 2–4 commit nhỏ/task nếu cần: schema/model, nghiệp vụ/API, giao diện, kiểm thử/tài liệu. Thay đổi nhỏ chỉ cần một commit. Không ép bằng số dòng hoặc tạo commit rỗng.
- Nhánh mới theo việc thật, ví dụ `feat/shipment-booking`, `fix/trip-completion`, `test/setup-smoke`; mở PR sau khi có kết quả kiểm tra. Không tạo nhánh/commit giả cho các tuần trong quá khứ.
- Ngày commit là ngày làm thực tế. Tháng trong bảng là lịch dự kiến để phân bố việc và thuyết trình thiết kế.

## Tự bảo vệ bài làm

Giải thích được bốn điểm: service nào nhận yêu cầu, bảng/cột nào được ghi, lỗi giữa chừng có rollback hay không, và kết quả nào là người dùng khai báo/mô hình/hệ thống tính. Tự thực hiện một ca lỗi và truy vấn DB kiểm chứng sẽ hữu ích hơn trình bày số lượng tính năng lớn.

## Mốc thực có bằng chứng

Các sửa MySQL/CO₂ của PR #5 và CI `854af40` diễn ra tháng 12 theo ngày Git thực tế. Nhánh readiness tiếp tục bằng commit mới ở ngày thực tế. Lịch sử được tái lập ngày trong một nhánh cũ đã có [tài liệu công khai riêng](../development/history-rewrite/README.md); không dùng nó để đánh dấu các tháng của lộ trình này đã hoàn thành.
