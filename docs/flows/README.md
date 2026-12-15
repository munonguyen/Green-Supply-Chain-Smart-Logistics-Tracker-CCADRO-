# Flow nghiệp vụ hiện hành — 13/12/2026

Bộ hình này mô tả mã nguồn của nhánh `fix/workflow-ui-and-capacity-controls`, kế thừa PR #13. Giữ **11 service nghiệp vụ, Gateway, Eureka và năm vai trò trung tâm ADMIN / OPERATOR / REVIEWER / DRIVER / CUSTOMER**. Đây là bản đồ nghiệp vụ của MVP và các module đang có; không phải tuyên bố toàn bộ BRD/production đã nghiệm thu.

Phần phân trang hub, đường ghi chuẩn và migration V013 được cập nhật cùng đợt [sửa query và tải đồng thời](../performance/QUERY_HARDENING_RESULTS_VI.md). Số liệu CI trong `VERIFICATION_VI.md` là mốc lịch sử #7; xem PR của nhánh hiện hành để biết CI mới.

Mở [bản HTML để chọn luồng, phóng to và xem mã nguồn](index.html). Nhấn một ô trong SVG/HTML sẽ mở file triển khai tương ứng trên GitHub. Đường dẫn dùng nhánh hiện hành; lịch sử thay đổi được cố định bằng commit/PR trong [bằng chứng kiểm tra](VERIFICATION_VI.md).

| Hình | PNG để trình bày | SVG để phóng to / in |
|---|---|---|
| Tổng quan toàn bộ nghiệp vụ | [01](images/01-tong-quan.png) | [01](images/01-tong-quan.svg) |
| Vận đơn → điều phối → chuyến → ePOD → CO₂ | [02](images/02-chuyen-xe-co2.png) | [02](images/02-chuyen-xe-co2.svg) |
| Kho/container → hub → giao cuối → COD → kết ca | [03](images/03-kho-hub-cod.png) | [03](images/03-kho-hub-cod.svg) |
| Doanh nghiệp → hợp đồng → thanh toán → email | [04](images/04-hop-dong-thanh-toan.png) | [04](images/04-hop-dong-thanh-toan.svg) |
| IAM, nhân sự, tài sản, sự cố, chat, năng lượng và DB | [05](images/05-ho-tro-va-du-lieu.png) | [05](images/05-ho-tro-va-du-lieu.svg) |

Nét liền chỉ hướng xử lý thông thường; nét đứt là nhánh có điều kiện. Các đầu vào hội tụ ở “kết ca” là những điều kiện cần kiểm tra, không có nghĩa cứ đi hết một nhánh là đủ kết ca. Xanh lá có test kịch bản liên quan; xanh dương có mã triển khai nhưng chưa nghiệm thu toàn chuỗi thực tế; vàng là cổng cần đối chứng thật; xám là hạ tầng. Màu không biểu thị phần trăm hoàn thành.

## Các ranh giới phải giải thích đúng khi demo

1. **Vận đơn, chuyến và kiện là ba đối tượng.** Luồng core dùng vận đơn/chuyến; `DELIVERED_POD` của manifest last-mile không tự đóng một trip đường dài. Nhánh kho/container chỉ áp dụng khi có hàng qua kho/container; không ép chuyến thường đi qua tất cả các bước.
2. **ePOD chưa đóng toàn chuyến.** Trip `DELIVERED` vẫn giữ xe/tài xế, nhận GPS chặng quay về. Đóng chu kỳ cần ePOD đúng vận đơn và tổng km/km rỗng hợp lệ; `COMPLETED` cập nhật vận đơn, điều phối và tài nguyên trong cùng giao dịch SQL.
3. **CO₂ là ước tính sau chuyến bằng dữ liệu khai báo.** Diesel tiêu thụ toàn chu kỳ × hệ số EPA 2025 (10.21 kg CO₂/US gallon / 3.785411784 L/US gallon). 20 L → 53.9439 kg CO₂ TTW. Không cộng phát thải chạy rỗng lần nữa. Lưu nguồn, phiên bản, căn cứ và lịch sử supersede. Xe chưa hỗ trợ bị `BLOCKED`, không ghi kết quả 0. Báo cáo tháng dùng mốc kết thúc chuyến theo UTC; không trộn với kết quả `PLANNING` tấn-km.
4. **ASN không chứng minh đã nhận hàng.** `SYNCED_TO_HUB` cần biên bản nhận thực tế trước `AT_HUB` và phân công. Tọa độ check-in là dữ liệu client/thiết bị cung cấp, được kiểm tra khoảng cách; chưa chống giả GPS. Số cuộc gọi là khai báo, chưa chứng minh cuộc gọi đã kết nối.
5. **COD tiền mặt cần hai bước.** POD ghi `COLLECTED_CASH` và tăng công nợ. Yêu cầu nộp tạo `PENDING_CONFIRMATION`, chốt danh sách kiện/số tiền và giữ nguyên công nợ. Điều hành khác người gửi kiểm tra chứng từ rồi xác nhận: phiếu `CONFIRMED`, kiện `REMITTED`, trừ đúng số đã chốt. Tiền thu thêm sau yêu cầu được giữ lại. QR khai báo `QR_PENDING_CONFIRMATION`, chỉ được tính là thu QR sau bước xác nhận độc lập.
6. **Kết ca không phải chuyển lương.** Chặn khi còn hàng phân công/đang giao/giữ/chờ hoàn, còn COD tiền mặt hoặc QR chờ xác nhận. Phiếu đối soát là ghi nhận nội bộ theo công thức cấu hình; không phải ngân hàng đã thanh toán. MVP một ca/ngày; POD trước đầu ca không được tính lại. Thu nhập tham khảo trên UI không thay thế phiếu máy chủ.
7. **Booking và thương mại có nhánh riêng.** Tạo đơn không tự thu tiền/ký hợp đồng. MSA/SPOT_TRIP, xác nhận bản ký, PayOS, đối soát thủ công/Net-30, hoàn tiền và email là các bước riêng theo quyền và điều kiện. Redirect không quyết định `PAID`. HMAC/API sandbox không chứng minh settlement ngân hàng thật; hash/text PDF không xác thực chữ ký pháp lý.
8. **Năm role core có phạm vi riêng.** REVIEWER xử lý tuyển dụng và chất lượng; Admin cấp role này, không tự ứng tuyển. OPERATOR xử lý điều hành hub khi có `assignedHubCode`; DRIVER dùng last-mile khi liên kết đúng shipper/hub. API backend vẫn chặn sai phạm vi, không dựa riêng route UI. Tài khoản/profile cũ được giữ tương thích; tuyển dụng/cấp quyền nâng cao chưa được thay toàn bộ bằng năm role.
9. **DB dùng chung, service vẫn tách.** MySQL lưu nghiệp vụ, GPS và Chat. Mỗi service kiểm soát giao dịch của mình; nhiều HTTP call không tự tạo giao dịch ACID xuyên service. Redis là hạ tầng hỗ trợ. Outbox/inbox Kafka là bất đồng bộ, cần retry/chống trùng. Không xem SSE hoặc email là xác nhận ngân hàng/DB đã lưu.

Các API nhận header `X-Auth-*` phải nằm sau Gateway/mạng nội bộ. Người dùng không được gọi thẳng service để tự khai quyền. Lượt kiểm tra SQL/MockMvc dùng header tin cậy làm fixture; kiểm tra Gateway/IAM là lớp riêng, không được diễn giải thành penetration test mọi endpoint.

## Những lỗi được sửa cùng bộ hình

- Bỏ tự xóa công nợ COD và tự ghi người thủ quỹ khi shipper mới gửi yêu cầu; thêm API xác nhận tiền mặt/QR bằng chứng từ, chống tự duyệt và duyệt trùng.
- Khóa ghi theo hub trong giao dịch `READ_COMMITTED`; lần tải entity tài chính đầu tiên diễn ra sau khóa, tránh dùng snapshot JPA cũ sau chờ khóa.
- Chặn POD trước xuất trạm/check-in, thiếu người nhận/OTP theo cấu hình; không sửa ngược POD đã chốt hoặc dùng field-action đổi trạng thái. Gửi lại POD không cộng tiền lần nữa.
- Chặn đóng ca qua API telemetry/hồ sơ, quét nhận tải khi chưa vào ca, tăng lần giao khi retry xuất trạm; giao lại reset check-in/cuộc gọi. Chỉ Điều hành nhận hàng hoàn.
- Không xóa mềm kiện đã phân công/đã có chứng từ; loại POD lịch sử khỏi phiếu ca hiện tại; phát sự kiện UI sau commit.
- Workspace live đọc một response đã lọc hub; không phụ thuộc danh sách giao nhận toàn cục của Asset (OPERATOR không có quyền đọc endpoint cũ đó). DRIVER chỉ thấy hồ sơ/ví shipper của mình và không đọc hàng inbound toàn hub.
- Giao diện live không ghi trạng thái giả khi API thất bại; đọc đúng envelope `data` của hub và `result` của các service khác. COD pending không làm giảm công nợ trên client. Phiếu ca chỉ hiện chốt sau kết quả máy chủ.
- Ảnh mẫu, người nhận/nhiệt độ/ký nhận điền sẵn chỉ có trong demo. UI live lấy vị trí thiết bị, không dùng tọa độ điểm đến làm GPS đo; bỏ nhãn geotag đã xác minh và chữ ký điện tử chưa có bằng chứng. Không trả OTP người nhận trong response hub.

Migration mới: **V012__hub_cod_confirmation.sql**. Biên nhận cũ giữ lịch sử và gắn `LEGACY_UNVERIFIED`; migration không thể chứng minh hay phục dựng đối soát thực tế trong quá khứ. Không tự chỉnh số dư cũ theo phỏng đoán.

## Tái tạo và bảo trì

Nguồn chỉnh sửa là [business-flows.json](business-flows.json); mỗi node có nhãn, nguồn triển khai và loại bằng chứng, mỗi edge có điều kiện. [controller-inventory.json](controller-inventory.json) liệt kê toàn bộ controller của 11 service nghiệp vụ để rà phạm vi; không phải chứng nhận mọi endpoint đã kiểm tra quyền.

```bash
# Cần Graphviz để render, chỉ dùng Python standard library.
python3 scripts/generate-business-flows.py
# Không cần Graphviz: xác minh source, edge và hash ảnh hiện hành.
python3 scripts/generate-business-flows.py --check
```

Khi đổi nghiệp vụ: sửa code/test, cập nhật JSON, render lại và đọc ảnh. Chỉnh ảnh bằng tay sẽ làm hash không khớp. Các file DOT nằm cùng ảnh để có thể sửa/thảo luận cách bố trí. [Ma trận tổng quan hệ thống](../readiness/SYSTEM_REVIEW_VI.md) vẫn ghi rõ các phần chưa nghiệm thu provider, thiết bị, tải và vận hành thật.

V014 thêm inbox cảnh báo, claim riêng theo loại sự kiện và audit phát lại. Outbox Shipment chỉ gửi HTTP các sự kiện điều phối; cảnh báo Tracking/Incident dùng outbox → Kafka với HTTP dự phòng cùng event ID. Xem [thay đổi Kafka/design system](../performance/KAFKA_DESIGN_FIXES_VI.md).
