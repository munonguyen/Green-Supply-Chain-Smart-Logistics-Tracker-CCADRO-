# Đánh giá toàn hệ thống — 12/12/2026

**Kết luận: luồng vận tải/CO₂ của MVP đã có bằng chứng kiểm thử tốt; toàn hệ thống chưa hoàn chỉnh ở mức toàn bộ BRD hoặc production.** Không quy đổi số test thành phần trăm hoàn thành, độ chính xác CO₂ hay cam kết SLA.

Mốc ứng dụng được đối chiếu: `854af40`, PR #5. [CI #12](https://github.com/munonguyen/Green-Supply-Chain-Smart-Logistics-Tracker-CCADRO-/actions/runs/48996069392) đạt **355/355 backend, 0 skip; 277/277 frontend; 92/92 workflow Gateway/IAM/MySQL/Redis; 6/6 chuyển lịch sử Chat**. Đợt readiness này bổ sung kiểm tra setup/start/smoke/stop và tài liệu, không thay thế bằng chứng của mốc đó bằng kết quả cũ.

## Kiến trúc và phạm vi thật

Có 13 ứng dụng Java: 11 service nghiệp vụ, Gateway và Eureka; 4 thư viện dùng chung. React dùng các portal Admin, Operations, Driver, Customer, Hub. Tài khoản trung tâm mới có ADMIN/OPERATOR/DRIVER/CUSTOMER; các luồng hub/hồ sơ tài khoản cũ còn tương thích riêng. MySQL chung lưu nghiệp vụ, GPS và Chat; Redis cho cache/quota/thu hồi token, Kafka cho sự kiện. Đây không phải database-per-service và không còn monolith như một số tài liệu cũ.

```mermaid
flowchart LR
  A[Admin / Điều hành / Tài xế / Khách] --> G[API Gateway]
  G --> I[Identity]
  G --> L[Asset / Shipment / Routing / Tracking / Carbon]
  G --> S[Incident / Notification / Payment / Hub / Chat]
  I --> D[(MySQL)]
  L --> D
  S --> D
  G --> R[(Redis)]
  S --> K[Kafka]
  E[Eureka registry] -. đăng ký service .-> G
```

## Ma trận mức hoàn thiện

| Phần | Bằng chứng hiện có | Kết luận / phần còn thiếu |
|---|---|---|
| IAM và 4 role | Tạo tài khoản, login/logout/revocation, UI route, kiểm tra chủ đơn/tài xế và giả header | Đạt kịch bản trung tâm đã thử. Chưa có kiểm toán object authorization toàn bộ endpoint chuyên biệt. |
| Xe/tài xế/checklist | Điều kiện phân công, 6 mục kiểm tra, giữ/giải phóng nguồn lực đúng mốc | Đạt luồng thử. Hồ sơ đủ điều kiện là fixture, không phải kiểm định xe/người thật. |
| Vận đơn và DB | Idempotency theo khách, 12 POST đồng thời → một đơn, rollback claim, dữ liệu hàng/lịch/ghi chú round-trip SQL | Đạt các quy tắc đã thử. Không suy ra mọi trường hợp nghiệp vụ ngoài kịch bản đều đúng. |
| Chuyến/ePOD | Giao hàng DELIVERED; chặng quay về còn mở; đóng chu kỳ COMPLETED đồng bộ nguồn lực; retry không đóng hai lần | Đạt một vận đơn/chuyến ở luồng kiểm tra; chưa nghiệm thu giao nhiều điểm, đổi tải hoặc phân bổ nhiều đơn. |
| Routing | Adapter OSRM, chọn phiên bản tuyến, UI phân công, báo thiếu mô hình | Tuyến bản đồ dự kiến. OSRM replay không xác nhận giới hạn cầu/đường tải nặng, giao thông hay tối ưu nhiên liệu thực địa. |
| GPS/tracking | Gửi GPS tổng hợp, phát hiện lệch/đổi tuyến ở các bài thử, GPS khi chặng rỗng còn mở | Chưa đối chứng thiết bị thật, mất tín hiệu ngoài hiện trường hoặc chất lượng vị trí toàn đội xe. |
| CO₂ và báo cáo | Nhiên liệu diesel khai báo × hệ số EPA; tách TTW CO₂, version, supersede/BLOCKED, báo cáo tháng UTC theo chủ đơn | Đạt ước tính có giới hạn. Chưa đo CO₂ trực tiếp, chưa có WTT/WTW đầy đủ, không chứng nhận ISO/GLEC hay sai số CO₂e thực địa. |
| Chat | 20 test, 9 integration MySQL; quyền, read/reaction/pin/mute, 12 gửi đồng thời, rollback/version; 11 kiểm tra Socket.IO qua Gateway | Đạt một Chat process. Chưa hỗ trợ/kiểm chứng fan-out nhiều instance. |
| Kho/container | 11 integration MySQL về lifecycle, kiểm tra/tồn kho/giao nhận; quyền ePOD theo tài xế | Có bằng chứng SQL quan trọng; chưa chạy lại toàn bộ màn hình kho/container trên mọi tình huống. |
| Hub/shipper/COD/ví/chốt ca | Có service, controller, portal và unit tests | Chưa có E2E đầy đủ trên nhánh hiện hành cho chuỗi nhập hub → phân công chặng cuối → thu COD → quyết toán. |
| Sự cố/điểm vi phạm | Có service/validation và test | Chưa nghiệm thu ngoài hiện trường, khiếu nại/điều chỉnh đồng thời xuyên toàn bộ portal. |
| Thanh toán/hợp đồng | 21 kiểm tra nghiệp vụ có callback sandbox ký đúng/sai và retry; CRUD/outbox riêng | Sandbox không chứng minh settlement PayOS/ngân hàng, email hợp đồng thật, hóa đơn pháp lý hoặc đối soát cuối ngày. |
| Notification/Kafka/email | Có outbox, retry, inbox/DLT và unit tests; cấu hình broker | Chưa nghiệm thu toàn chuỗi broker thật + nhà cung cấp thật, replay sau lỗi và queue backlog theo tải. Compose Kafka còn phục vụ phát triển; không coi là broker production bền vững. |
| Hồ sơ DN/tuyển dụng | Có API/portal, kiểm tra quyền và validation | Chưa có nghiệm thu toàn bộ tài liệu nhạy cảm, mời ký, từ chối hồ sơ và luồng khôi phục lỗi ngoài demo. |
| Frontend | 277 test/lint/build; đã chạy UI Admin → khách → điều hành → tài xế; retry booking sau mất response | Chưa rà mọi tab, mọi fallback/demo, mobile/accessibility và bundle lớn. Unit pass không đồng nghĩa 100% giao diện đã hoàn thiện. |
| Hạ tầng/security/DR | Gateway có fixture security/HA; MySQL restore 106 bảng/343 hàng khớp fingerprint ở lượt SQL; có health/metrics | Chưa nghiệm thu môi trường đích, firewall/mTLS, giám sát trực, workload thực, offsite/PITR/khôi phục vùng khác. Các số đo cục bộ không phải SLA. |
| Setup và tài liệu | Phát hiện script/README sai trong lượt này; đang bổ sung runner kiểm tra cài sạch | Chỉ đánh dấu đạt khi setup → Admin mới → 13 JVM + frontend → smoke → stop chạy xong. |

## Các lỗi cụ thể phát hiện trong đợt tổng quan

| Mức | Lỗi trước sửa | Sửa trong nhánh readiness |
|---|---|---|
| P0 | `dev-stop.sh` dùng `lsof ... | kill -9`, có thể dừng process không thuộc project | Ghi PID + boot/start tick + project root; chỉ signal process group được xác minh, bỏ bản ghi cũ không phát tín hiệu; không tìm process theo cổng |
| P1 | Smoke bỏ qua backend offline, dùng `admin/123`, gọi route có tác dụng ghi và vẫn có thể báo “system ready” | Smoke chỉ đọc, cần phiên thật, tất cả lỗi/thiếu điều kiện làm exit nonzero; không tự tạo tuyến/GPS |
| P1 | GPS simulator không gửi được vẫn ghi “completed successfully”, ID cố định và thiếu auth | Live cần trip/vehicle/token được chỉ định; lỗi trả nonzero; dry run ghi rõ không gửi dữ liệu |
| P1 | Setup chỉ `test-compile`, không đóng gói JAR/build frontend/cài tool Admin; start có thể nhận cổng khác là service đang chạy | Setup đóng gói/build/cài venv; start kiểm tra cổng và record, chờ readiness từng service; hỗ trợ port/URL riêng |
| P1 | README trộn monolith/Boot 3/port cũ và carbon “authoritative GLEC” | README hiện hành nêu microservices/MySQL/TTW, lệnh cài và giới hạn thật |
| P1 | `main`/nhiều nhánh snapshot không có các sửa mới; lịch sử cũ đã được tái lập ngày và có nhánh không chung tổ tiên | Bản đồ nhánh, inventory SHA, thứ tự review và cảnh báo ancestry; không force-push/merge lịch sử khác gốc |

## Thứ tự công việc còn lại

1. Hoàn tất CI cài sạch; ưu tiên một kịch bản demo được tái lập từ DB trống và Admin do người dùng tạo.
2. Rà từng tab live còn fallback/demo, nhất là container/đội tài xế/KPI/đối soát; bổ sung E2E theo quyền thật cho các luồng muốn đưa vào demo.
3. Chọn rõ phạm vi bảo vệ: MVP vận tải/TTW hay toàn BRD. Với intern, dùng luồng chính và giữ các module phụ ở trạng thái chưa nghiệm thu; không thêm nghiệp vụ chỉ để làm số lượng tính năng lớn hơn.
4. Nếu dùng thực tế: nghiệm thu hub/COD/ca, provider thanh toán/email, broker/outbox, tài liệu và quyền object; sau đó thử tải/backup/khôi phục và vận hành.
5. Nếu công bố độ chính xác phát thải: thu dữ liệu nhiên liệu đã đối soát, hệ số phù hợp nhiên liệu/địa điểm/năm và đối chứng thực địa. Phép nhân đúng không chứng minh độ chính xác CO₂e.

Bằng chứng setup mới ở artifact `development-setup` của CI nhánh readiness. Lượt cài sạch cục bộ đầu tiên bị Docker hết dung lượng khi tạo container; được ghi là **bị chặn**, không phải pass. Chỉ tài nguyên của lượt thử đó được dọn; dữ liệu MySQL/Redis cũ không bị dừng/xóa.

## Bổ sung ngày 13/12/2026 — PR #7

Bộ [flow toàn bộ nghiệp vụ](../flows/README.md) đối chiếu trạng thái/API/mã nguồn và phân biệt luồng core với nhánh nâng cao. Hub đã bổ sung xác nhận COD độc lập, giao dịch khóa theo hub, chặn đi tắt ca/POD và test MySQL/HTTP thật; UI live bỏ một số fallback thành công và bằng chứng mẫu. Bằng chứng mới tại [VERIFICATION_VI.md](../flows/VERIFICATION_VI.md). Không nâng kết luận thành toàn BRD/production hoàn chỉnh; luồng xuyên tất cả portal, provider thật và hiện trường vẫn cần nghiệm thu riêng. CI setup PR #6 đã đạt trên head `4cbb0ea` (run 49010397334); sự cố hết dung lượng cục bộ trước đó không được coi là pass.
