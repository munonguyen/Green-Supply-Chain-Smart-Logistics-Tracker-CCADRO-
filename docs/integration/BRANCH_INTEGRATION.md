# Hợp nhất nhánh và xác định đúng giao diện hiện tại

Bản nền đúng là `develop` tại `f4b1dca5535c8983c691dd9ccf7164f99e8b4448` (24/11/2026). `main` tại `88a5fcf` còn là monolith ban đầu ngày 22/10/2026. Các ảnh và đánh giá của nhánh local `codex/operations-3d` trước đó xuất phát từ nền `main`; chúng không đại diện cho giao diện hiện tại trên `develop`.

## Kết quả đối chiếu

- Đã fetch toàn bộ 53 nhánh remote, gồm `main`, `develop`, 15 nhánh `initial/*`, 15 nhánh `complete/*` và 21 nhánh `feature/*`.
- Các cặp `feature/<service>` và `complete/<service>` cùng trỏ tới một commit. Các nhánh `initial/*` là tổ tiên của các nhánh dịch vụ tương ứng.
- `develop` đã chứa các chức năng dịch vụ qua cherry-pick và các merge mới hơn: 4 vai trò chính, nghiệp vụ bưu cục/chặng cuối, kiểm định container, nhiên liệu, các portal doanh nghiệp và đồng bộ thông báo/chat.
- Trên `codex/integrate-all-branches`, đã thực hiện 15 merge commit cho các nhánh `complete/*`. Sau đối chiếu, toàn bộ 53 đầu nhánh remote tại thời điểm chụp đều là tổ tiên của nhánh tích hợp.
- Trước khi bổ sung tài liệu và công cụ kiểm tra, cây mã nguồn sau hợp nhất giống hệt `develop`. Không có tính năng độc lập bị thiếu cần chép lại từ các nhánh dịch vụ. Các xung đột là lịch sử song song của những file đã được tích hợp và sau đó nâng cấp trên `develop`.

## Quy tắc xử lý xung đột

Dùng merge thông thường và kiểm tra từng nhóm file trùng. Giữ triển khai mới hơn trên `develop` ở các file có xung đột: phân quyền gateway 4 vai trò, chuẩn JSON, luồng vận hành và cấu trúc portal hiện tại. Không dùng chiến lược merge toàn nhánh `ours` để giả lập việc nhập mã nguồn.

Sáu component frontend cũ xuất hiện lại ở đường dẫn phẳng đã được đối chiếu với vị trí mới trong `shared/components/account`, `search` và `ui`. Không tạo thêm bản trùng của chúng; các portal hiện tại đã import các module mới. Chi tiết từng nhánh và file được ghi trong [manifest](remote-branches.json).

Các thay đổi của `codex/operations-3d` được giữ nguyên trên nhánh riêng, chưa ghép trực tiếp vào hệ thống hiện tại vì có kiến trúc, danh tính vai trò và hợp đồng API khác. Mọi điều chỉnh tiếp theo phải dựa trên portal/API hiện tại, không thay chúng bằng giao diện của nhánh cũ.

## Tái kiểm tra

```sh
git fetch origin '+refs/heads/*:refs/remotes/origin/*'
python3 scripts/verify-branch-integration.py
```

Script kiểm tra ancestry của các SHA đã chụp trong manifest. Sau lần tái lập ngày lịch sử được yêu cầu, SHA gốc có thể chỉ còn trên nhánh backup. Khi đó script dùng đúng bảng [cũ → mới](../development/history-rewrite/commit-map-20261210.csv), buộc SHA mới là tổ tiên của HEAD và đối chiếu cây mã nguồn của cả hai commit phải giống hệt nhau. Thiếu object gốc, sai cây hoặc không có ancestry đều thất bại; không tự coi một dòng ánh xạ là bằng chứng hợp nhất. Lệnh fetch trên lấy cả nhánh backup để đối chiếu. Nhánh remote có commit mới sau thời điểm chụp vẫn cần được kiểm tra riêng; script không thay cho kiểm thử hành vi.

Nhánh tích hợp giữ frontend React/Vite theo cấu trúc `frontend/src/systems/*`, 13 module backend và migrations tại `backend/db/migration`. Các tài khoản, dữ liệu local và kết quả kiểm thử của monolith không được dùng để khẳng định kết quả cho kiến trúc này. Chạy runtime trên database riêng để không làm thay đổi schema/data đã dùng cho phiên kiểm thử trước.

## Các lỗi tích hợp được phát hiện và sửa khi chạy nguồn hiện tại

1. **V059 không chạy được trên schema chuẩn:** SQL dùng `roles.is_system_role`, trong khi V018 và entity `Role` dùng `is_system_fixed`. Đã sửa V059 về tên cột chuẩn. 59 migrations đã được thực thi trên database local mới `ccadro_integrated`; database của nhánh monolith không bị thay đổi. Không chạy `flyway repair`. Nếu một môi trường đã áp dụng bản V059 cũ với schema tùy biến, cần đối chiếu checksum/schema trước khi cập nhật; không tự sửa lịch sử của môi trường đó.
2. **OPERATOR bị ánh xạ thành CUSTOMER khi đăng nhập thật:** `useLiveIdentity.identityProfile` chưa đưa OPERATOR vào danh sách vai trò ưu tiên. Đã bổ sung để profile do server trả về giữ đúng role, quyền và portal nội bộ.
3. **Menu OPERATOR dẫn tới các route bị chặn:** App đã có sidebar OPERATOR nhưng các nhóm route điều vận, container, kiểm định và carbon vẫn chỉ nhận role cũ. Đã đồng bộ các nhóm route vận hành và mục an toàn. Các trang quản trị tài khoản vẫn giới hạn ADMIN; thêm test chặn OPERATOR vào `/admin/users`.

## Kết quả xác minh trên nhánh tích hợp

- 53/53 SHA của nhánh remote trong manifest nằm trong lịch sử nhánh tích hợp.
- 13 module backend đóng gói thành công; cả 13 phản hồi readiness, bao gồm Eureka, Gateway và Chat.
- 223 backend tests đã chạy thành công, gồm 7 integration tests Chat chạy riêng với MongoDB test. Không dùng kết quả backend của nhánh monolith để thay thế.
- 194 frontend tests đạt; lint và production build đạt. Build vẫn cảnh báo bundle lớn; chưa thực hiện tối ưu tải gói ở lượt hợp nhất này.
- 10 tài khoản fixture local qua kiểm tra login, role, `/users/me`, logout và token bị thu hồi. OPERATOR đã đăng nhập qua UI đúng `/portal`, mở được `/containers`; API từ chối OPERATOR tạo tài khoản với HTTP 403.
- 9 ảnh được chụp lại từ lần chạy này: public, login, Admin, Operator, container, Driver, Customer, bưu cục và Customer mobile. Các ảnh UI trước đó của `codex/operations-3d` không dùng làm bằng chứng cho phiên bản hiện tại.

Runtime local dùng database riêng, MongoDB riêng và các port business service 18080–18090 để tránh port dành cho Cloud; Gateway ở 8888, frontend ở 5173. Kafka listener/outbox bị tắt trong phiên chụp UI, email ở SANDBOX. Đây là kiểm tra tích hợp nguồn và portal, chưa phải kiểm thử tải hay xác nhận mọi nghiệp vụ realtime/thanh toán ngoài thực tế.
