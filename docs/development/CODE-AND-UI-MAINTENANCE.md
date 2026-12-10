# Cấu trúc code và kiểm tra giao diện

Đợt cập nhật 10/12/2026 tách workspace nhiên liệu/CO₂ thành các phần có trách nhiệm riêng:

| Thành phần | Trách nhiệm |
| --- | --- |
| `CarbonAuditHub.jsx` | Ghép màn hình, thông báo, chỉ số và điều hướng |
| `useEnergyWorkspace.js` | Tải dữ liệu, quản lý bản nháp và thực hiện nghiệp vụ qua API |
| `energyModel.js` | Nhãn trạng thái, chuyển đơn vị, kiểm tra đầu vào và tạo request |
| `components/EnergyOverview.jsx` | Chuỗi bằng chứng, trạng thái kiểm chứng và nguồn hệ số |
| `components/EnergyProfiles.jsx` | Hồ sơ xe theo nhóm thông số |
| `components/EnergyScenario.jsx` | Điều kiện thử và kết quả ước tính |
| `components/EnergyMeasurements.jsx` | Danh sách thẩm định và nộp phép đo |
| `components/EnergyReviewDialog.jsx` | Đối chiếu bằng chứng, giữ focus và ghi quyết định |
| `components/EnergyNavigation.jsx` | Điều hướng bằng chuột/bàn phím và trạng thái tab |
| `energy-audit.css` | Màu theo theme, bố cục, chuyển động và responsive |

Hai stylesheet cũ `benchmark.css` và `carbon-audit.css` đã được bỏ sau khi kiểm tra không còn import.

## Các ràng buộc cần giữ

- Bản nháp thử kịch bản và bản nháp phép đo thực tế là hai trạng thái riêng. Không tự chuyển giả thiết sang dữ liệu đã đo.
- Kết quả ước tính chỉ hiện khi còn khớp hồ sơ xe, tải trọng và các đoạn vận hành đã gửi. Phản hồi chậm của đầu vào cũ không được ghi đè kết quả hiện tại.
- Không đổi ô bắt buộc còn trống thành số 0. Ô dốc/gió/đề-pa chưa biết giữ `null`; số 0 đã nhập vẫn giữ đúng nghĩa của nó.
- Hủy lần đọc tổng quan trước khi tải lại; nguồn lỗi hiển thị chưa có dữ liệu, không giữ số cũ như thể vừa được cập nhật. Lỗi tải hồ sơ không được mô tả như một đội xe rỗng.
- Chỉ mở quyết định thẩm định khi đọc được bằng chứng gốc. Không tự duyệt số liệu của cùng tài khoản dù khác cách viết hoa.
- Không dùng JSON thô để thay cho bảng đối chiếu nghiệp vụ trong giao diện.

## Quy ước chia commit

Mỗi commit giải quyết một mục đích có thể mô tả và kiểm tra độc lập. Đợt này tách thành: cấu trúc component; sửa tính toàn vẹn của trạng thái; thiết kế UI và khả năng dùng bàn phím; dọn style không dùng; tài liệu lịch sử và kiểm chứng.

Dùng tiêu đề có phạm vi cụ thể, chẳng hạn `refactor(carbon): …`, `fix(carbon): …`, `feat(carbon-ui): …`, `chore(carbon): …` và `docs(history): …`. Với thay đổi nghiệp vụ, phần mô tả commit nêu hành vi được sửa và kiểm tra liên quan. Lịch sử đã được tái lập mốc ngày theo yêu cầu; [changelog theo tháng](CHANGELOG-2026-06-12.md) và [biên bản đối chiếu](history-rewrite/README.md) phân biệt ngày gốc với ngày được phân bổ lại.

## Kiểm tra

Từ thư mục `frontend`:

```sh
npm run lint
npm test -- --run
npm run build
```

Các kiểm thử mới bao phủ tách bản nháp, phản hồi đến muộn, ô trống/đơn vị/múi giờ, số lần đề-pa nguyên, danh tính thẩm định, nguồn lỗi, thao tác tab, giữ/khôi phục focus và chặn bằng chứng JSON hỏng.

ESLint đạt; toàn bộ **251 kiểm thử trong 54 file** đã đạt. Build production đạt, với cảnh báo chunk lớn nêu bên dưới.

Kiểm tra Chromium trực tiếp đã thử desktop 1440 px; các độ rộng 1024, 768, 390 và 320 px; theme sáng/tối; kịch bản tính qua API trên cơ sở dữ liệu QA; mở/đóng thẩm định mà không ghi quyết định. Không phát hiện tràn ngang hay lỗi JavaScript trong các bước này. Ảnh được lưu ngoài repository.

Dữ liệu QA phục vụ kiểm tra giao diện, không chứng minh độ chính xác nhiên liệu/CO₂ thực địa. Dữ liệu vận hành không được thêm hồ sơ hay phép đo giả lập. Build vẫn có cảnh báo kích thước chunk hiện có; đợt này chưa thay cơ chế tải module toàn ứng dụng.
