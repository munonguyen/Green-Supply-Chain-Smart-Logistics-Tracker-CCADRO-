# Đề xuất đo lường và kiểm chứng phát thải logistics cho Verdant

Ngày: 2026-12-11. Đối chiếu mã nguồn tại `8d8edfb64efdd2eaa36e2fc9ce933bf592e5bcf5`. Đây là đề xuất thiết kế, chưa phải kết quả đo trên đội xe hay xác nhận tuân thủ tiêu chuẩn.

**Khuyến nghị:** xây dựng hệ thống đo đạc, báo cáo và kiểm chứng (MRV) lấy nhiên liệu/điện tiêu thụ thực tế đã đối soát làm dữ liệu chính. Dùng dữ liệu hành trình và tải trọng để xác định phạm vi, kiểm tra và phân bổ. Tái sử dụng phần năng lượng/hiệu chỉnh đã có, hợp nhất với sổ phát thải sau chuyến.

Phạm vi đầu tiên: vận tải đường bộ, gồm đầu kéo/xe tải và thiết bị phụ trợ. Các công đoạn kho/hub được ghi thành thành phần riêng khi báo cáo toàn chuỗi. CO₂ do đốt nhiên liệu và CO₂e toàn chuỗi năng lượng là hai chỉ tiêu có phạm vi khác nhau.

## 1. Những gì đã có và điểm cần sửa

| Thành phần hiện tại | Đánh giá từ mã nguồn | Hướng xử lý |
|---|---|---|
| `EnergyService` / `EnergyModel.actualConsumed` | Có bộ đếm CAN, cân bằng bồn, khoảng đo theo chuyến, duyệt độc lập và lịch sử sửa số liệu | Tái sử dụng, bổ sung nguồn thiết bị tự động và chứng cứ có thể xác minh |
| `Calibration` | Có chia dữ liệu theo thời gian, giữ lại tập kiểm chứng, không tự sinh điểm chính xác | Tái sử dụng cho dự báo nhiên liệu; bổ sung kiểm chứng theo xe/điều kiện vận hành |
| `EnergyService.observation` / `FuelFactors` | Kết quả được duyệt hiện chủ yếu là CO₂ TTW của động cơ; phụ trợ chỉ khi có phép đo riêng | Mở rộng thành các thành phần TTW/WTT CO₂e theo nguồn năng lượng; giữ nhãn phạm vi rõ ràng |
| `EmissionAccountingService` | Luồng carbon chính vẫn là khối lượng × quãng đường × hệ số, gắn `DISTANCE_FACTOR_ESTIMATE` | Dùng làm dự toán/fallback được công bố; ưu tiên kết quả năng lượng đã đối soát cho kế toán thực tế |
| `PodService` | Gắn `GPS_ACTUAL` cho dữ liệu ePOD, đặt chạy rỗng bằng 0, tính carbon rồi gọi hoàn tất chuyến | Đối chiếu với Tracking; ePOD xác nhận giao hàng, việc chốt sổ phát thải cần bước đối soát riêng |
| Chọn hệ số | Có `findFirst()`, chưa chọn đầy đủ theo loại xe/thời kỳ; có fallback hệ số chạy rỗng 0,55 | Chọn đúng một phiên bản phù hợp; thiếu hoặc mơ hồ thì giữ trạng thái chưa đủ dữ liệu |

Tên hàm hoặc chú thích “GLEC/ISO” không thay thế hồ sơ chứng minh phương pháp và dữ liệu phù hợp tiêu chuẩn.

## 2. Nguồn dữ liệu và thiết bị

| Dữ liệu | Nguồn ưu tiên | Đối chiếu và giới hạn |
|---|---|---|
| Nhiên liệu động cơ | Bộ đếm tổng tiêu thụ CAN/FMS/J1939 đã kiểm chứng theo OEM, hoặc lưu lượng kế phù hợp đã hiệu chuẩn | Kiểm tra đơn vị, độ phân giải, reset/rollover và độ lệch theo xe; không mặc định mọi tín hiệu ECU đều chính xác |
| Cân bằng nhiên liệu | Lượng đầu kỳ + lượng nạp − lượng cuối kỳ − lượng tháo/chuyển ra | Đo trong điều kiện có kiểm soát; tách thất thoát, rò rỉ, chuyển bồn. Lượng mua trên hóa đơn không tự động bằng lượng đã đốt |
| Điện xe/thiết bị | Công tơ phù hợp tại điểm sạc/đo, có thông tin tổn thất và khoảng đo | Phải ghép đúng kWh với ranh giới của hệ số. Chênh lệch SOC không tự động bằng điện lấy từ lưới |
| Hành trình | Odometer + GPS có thời gian, chất lượng tín hiệu và dấu nhận dữ liệu | Phát hiện mất GPS, nhiễu lúc dừng, nhảy vị trí; bổ sung map matching theo điều kiện, không tự sửa đường để tạo độ chính xác giả |
| Tải trọng, hàng lên/xuống | Phiếu cân/cân cầu, WMS/TMS, sự kiện giao nhận | Theo từng chặng khi có nhiều điểm giao/nhận; lưu cả tải trọng rỗng và hàng thực tế |
| Máy lạnh, PTO, máy phát | Công tơ/bộ đếm riêng nếu chưa nằm trong phép đo tổng | Nếu bộ đếm động cơ đã bao gồm PTO/chạy chờ, không cộng lại một lần nữa |

Thiết bị đo khí thải di động PEMS hoặc thiết bị tham chiếu có hiệu chuẩn phù hợp được dùng trong chiến dịch kiểm chứng mẫu. Hoạt động đại trà ưu tiên đo năng lượng đã đối soát; phần phát thải thượng nguồn vẫn phải tính theo hệ số phù hợp.

Tần suất thu thập lựa chọn theo độ phân giải thiết bị và nhu cầu chia chặng. Có thể bắt đầu thí điểm với dữ liệu 1–5 giây khi xe hoạt động; cấu hình cuối cần đo chi phí, chất lượng và tải hệ thống. Bộ đếm có bước nhảy lớn không tạo ra phép đo chặng ngắn chính xác chỉ nhờ tăng tần suất gửi.

## 3. Một sổ hoạt động thống nhất

```mermaid
flowchart LR
    A[CAN / đồng hồ / công tơ] --> C[Dữ liệu gốc và kiểm tra chất lượng]
    B[GPS / odometer / phiếu cân / giao nhận] --> C
    C --> D[Chặng và chu kỳ vận hành]
    D --> E[Đối soát năng lượng]
    E --> F[Sổ phát thải có phiên bản]
    G[Hệ số phát thải đã duyệt] --> F
    F --> H[Phân bổ đơn hàng]
    H --> I[Báo cáo CO2 và CO2e theo phạm vi]
```

Mỗi sự kiện cần có `vehicleId`, `deviceId`, `meterId`, thời gian đo/nhận, đơn vị, giá trị, số thứ tự chống phát lại, trạng thái chất lượng, chứng cứ và thông tin hiệu chuẩn. Thiết bị phải được xác thực; gói tin lặp không được cộng lại. Dữ liệu gốc được giữ bất biến theo chính sách lưu trữ, kèm hàm băm và liên kết chứng cứ.

Các nhóm dữ liệu cần liên kết:

- `measurement_event`: dữ liệu gốc từ thiết bị và chứng từ.
- `operation_leg`: chặng có tải, rỗng, chờ, giao nhận, thay đổi tải trọng.
- `energy_reconciliation`: chỉ số đầu/cuối, nạp/tháo, phương pháp, chênh lệch đối soát, người duyệt.
- `factor_revision`: hệ số bất biến theo phiên bản.
- `emission_component`: TTW/WTT, loại khí, nguồn năng lượng, thiết bị chính/phụ và phạm vi.
- `shipment_allocation`: chính sách và kết quả phân bổ.
- `calculation_run`: phiên bản mã, dữ liệu, hệ số, chính sách và kết quả thay thế bản nào.

Sửa dữ liệu phải tạo phiên bản mới, giữ lịch sử bản cũ. Duyệt nghiệp vụ và chất lượng đo là hai thuộc tính riêng: người duyệt không thể biến một tín hiệu chưa được hiệu chuẩn thành phép đo chuẩn.

## 4. Công thức và ranh giới

Với một nguồn năng lượng có hệ số cùng đơn vị và phạm vi:

`E_TTW = A × EF_TTW`; `E_WTT = A × EF_WTT`; `E_WTW = E_TTW + E_WTT`.

`A` có thể là lít, kg nhiên liệu, MJ hoặc kWh, tùy định nghĩa hệ số. Không nhân lượng lít với hệ số theo tấn-km. Nếu các khí có đơn vị hoạt động khác nhau, tính riêng từng khí rồi quy đổi CO₂e bằng bộ GWP được lựa chọn và công bố.

Phải ghi riêng:

- CO₂ TTW từ đốt nhiên liệu.
- CO₂e TTW gồm các khí liên quan theo phương pháp phù hợp.
- CO₂e WTT từ sản xuất/cung cấp năng lượng.
- CO₂ sinh học, nếu có, theo quy tắc báo cáo được áp dụng.
- Phụ trợ, điện và công đoạn hub nằm trong phạm vi nào.

Xe điện có thể không có phát thải ống xả, nhưng phần năng lượng thượng nguồn vẫn cần tính. WTW vận tải không tự động bao gồm sản xuất xe và hạ tầng; nếu mở rộng sang vòng đời phải khai báo ranh giới mới.

Nếu đã đo tổng nhiên liệu toàn chu kỳ, lượng đó đã bao gồm chạy rỗng/chờ nằm trong khoảng đo. Chặng dùng để phân bổ, không cộng thêm hệ số chạy rỗng lên lượng nhiên liệu tổng một lần nữa. Nếu dùng mô hình dự báo từng chặng thì mỗi chặng, gồm chặng rỗng, được tính đúng một lần.

Khi thiếu WTT nhưng có phép tính TTW hợp lệ, có thể công bố TTW với nhãn rõ ràng; không trình bày đó là tổng WTW. Dữ liệu thiếu không được biến thành số 0. Việc xe hoàn tất vận chuyển tách khỏi việc kết quả phát thải đã đủ điều kiện chốt sổ.

## 5. Danh mục hệ số có kiểm soát

Mỗi phiên bản cần có loại hoạt động, đơn vị đầu vào/đầu ra, loại nhiên liệu và tỷ lệ pha trộn, phạm vi địa lý/năm áp dụng, ranh giới TTW/WTT/WTW, loại khí/GWP, nguồn tài liệu, hàm băm, độ bất định nếu được công bố và người duyệt.

Hệ số điện phải phù hợp thị trường/địa điểm và kỳ báo cáo; lựa chọn location-based/market-based phải theo phương pháp được áp dụng và công bố. Hệ số nhiên liệu phải tương thích nhiên liệu thực tế. Chuẩn Euro không thay thế dữ liệu tiêu thụ; loại xe và công nghệ động cơ còn ảnh hưởng lựa chọn các hệ số khí khác và mô hình năng lượng.

Chọn đúng một phiên bản hợp lệ. Hai bản cùng phù hợp hoặc thiếu căn cứ thì cần xử lý trước khi duyệt. Kết quả phải trỏ về đúng `factor_revision_id`, không chỉ mang nhãn chung như “GLEC v3”. Giữ khả năng tái lập kết quả sau khi danh mục được cập nhật.

Nguồn tham khảo có thể gồm GLEC Framework, nguồn chính thức theo thị trường, tài liệu nhà cung cấp nhiên liệu và EPA/nguồn quốc gia cho đúng phạm vi. Không tự động dùng hệ số nước ngoài cho mọi đội xe Việt Nam mà không đánh giá tính phù hợp.

## 6. Quy trình logistics

1. Khi điều phối: gắn xe, nhiên liệu, thiết bị, hiệu chuẩn và phiên bản hồ sơ; tạo chu kỳ/chặng dự kiến.
2. Khi xuất bến: ghi mốc nhiên liệu/điện, odometer, tải thực tế và thời gian có thể đối chiếu.
3. Khi vận hành: nhận telemetry, ghi nạp/tháo/sạc, chờ/PTO/máy lạnh, mất tín hiệu và giao nhận từng chặng.
4. Khi có ePOD: xác nhận giao hàng và thay đổi tải; tiếp tục ghi các chặng còn lại thuộc chu kỳ, gồm chạy rỗng có liên quan.
5. Khi kết thúc chu kỳ: đối soát đầu/cuối và nguồn độc lập, xác định phần thiếu và sai lệch.
6. Tính các thành phần phát thải bằng hệ số đã duyệt, phân bổ đơn hàng, kiểm tra bảo toàn tổng.
7. Duyệt độc lập; xuất báo cáo có phiên bản, phạm vi, nguồn dữ liệu, chất lượng và bất định.

Với nhiều đơn hàng: chia chặng tại các điểm thay đổi tải. Theo chính sách khối lượng–quãng đường khi phù hợp:

`E_i,leg = E_leg × (m_i × d_i,leg) / Σ(m_j × d_j,leg)`.

Chặng rỗng có mẫu số khối lượng hàng bằng 0 nên phải được phân bổ theo chính sách chu kỳ/nhóm hoạt động công bố trước, không bỏ qua. Nếu thể tích/pallet là giới hạn vận chuyển thực tế, cần phương pháp phân bổ có căn cứ và được áp dụng nhất quán. Tổng phân bổ phải khớp tổng phát thải trong cùng phạm vi, trong sai số làm tròn được quy định.

## 7. Kiểm chứng độ chính xác

Đánh giá ba phần riêng biệt: chất lượng phép đo năng lượng, chất lượng hệ số và chất lượng phân bổ. Tập đo đối chứng phải độc lập với dữ liệu dùng hiệu chỉnh.

Đề xuất pilot 10–20 xe đại diện, phủ tải nhẹ/nặng, đường đô thị/đường dài, chờ nhiều, thiết bị phụ trợ và điều kiện mùa vụ phù hợp. Cỡ mẫu chính thức phụ thuộc biến thiên, độ chính xác thiết bị và mục tiêu báo cáo; số lượng xe/chuyến này chưa phải bảo đảm thống kê.

Với mô hình dự báo hiện tại, cấu hình mặc định cần ít nhất 30 mẫu trong mỗi phần train/holdout. Với chia 70/30, thường cần tối thiểu khoảng 100 chuyến được duyệt **cho mỗi hồ sơ xe được kiểm chứng**, có thể nhiều hơn khi các mốc thời gian trùng nhau hoặc mẫu không đạt chất lượng. Không lấy 100 chuyến trộn toàn đội xe để tuyên bố mọi hồ sơ đã được kiểm chứng.

Theo dõi WAPE, signed bias, MAE và sai số phân vị theo nhóm xe/điều kiện, cùng dữ liệu thiếu và drift. Mục tiêu khởi đầu để thỏa thuận pilot có thể là sai lệch nhiên liệu tổng không quá 3–5% so với nguồn tham chiếu phù hợp, với kiểm soát sai lệch hệ thống riêng. Đây là tiêu chí đề xuất cho nhiên liệu, không phải yêu cầu ISO hay cam kết CO₂e sai số tương ứng. Phải đặt mục tiêu dựa trên năng lực thiết bị và kết quả thực địa.

Báo cáo bất định của hệ số và phân bổ riêng; chỉ xây dựng khoảng tin cậy/bất định tổng khi có dữ liệu và mô hình thống kê phù hợp. Các sai lệch hệ thống hoặc hệ số dùng chung có tương quan cần được xử lý, không giả định tất cả độc lập.

## 8. Thứ tự triển khai

**P0 — bảo đảm ý nghĩa của kết quả:** hợp nhất hai đường tính trong `EnergyService` và `EmissionAccountingService`; bỏ lựa chọn hệ số mơ hồ/fallback không có căn cứ; tách ePOD, hoàn tất chuyến và duyệt phát thải; quản lý chặng rỗng; phân biệt ước tính, tính từ năng lượng đã đối soát và thiếu dữ liệu.

**P1 — dữ liệu đo:** kết nối nguồn CAN/FMS/công tơ thực, quản lý thiết bị/hiệu chuẩn, kiểm tra gói tin/đơn vị/reset, lưu chứng cứ và đối soát theo khoảng đo.

**P2 — sổ phát thải và phân bổ:** bổ sung hệ số có phiên bản, thành phần TTW/WTT CO₂e, thiết bị phụ trợ/điện, phân bổ đa đơn và kiểm tra bảo toàn tổng. Nguồn phụ trợ dùng nhiên liệu khác phải chọn hệ số riêng.

**P3 — nghiệm thu thực địa:** pilot, đối chứng, giữ tập kiểm chứng độc lập, theo dõi drift và kiểm tra từ đầu đến cuối. Chỉ công bố phạm vi/độ chính xác đã được chứng minh.

Các tình huống bắt buộc: chạy rỗng; chờ/PTO; nạp nhiên liệu giữa chuyến; reset bộ đếm; gói trùng/mất; nhiều điểm giao; hai đơn chung xe; phụ trợ; EV/sạc nếu áp dụng; thiếu/nhầm đơn vị hệ số; sửa chứng cứ; ePOD gửi lại; tổng phân bổ không khớp; thiếu thành phần WTT; phép đo chưa được duyệt. Chốt sổ không được thực hiện hai lần cho cùng một hoạt động.

Giữ ba chỉ tiêu riêng: phát thải thực tế tính từ năng lượng; dự toán; và giảm phát thải so với baseline. Chỉ tiêu giảm phát thải cần baseline có cùng phạm vi và dịch vụ tương đương; tín chỉ bù trừ được báo cáo riêng với tổng phát thải hoạt động.

## 9. Nguồn và giới hạn

- ISO 14083:2023 — https://www.iso.org/standard/78864.html
- Smart Freight Centre, GLEC — https://smartfreightcentre.org/page/glec
- US EPA, GHG Emission Factors Hub — https://www.epa.gov/climateleadership/ghg-emission-factors-hub

Các trang nguồn đã được kiểm tra truy cập khi lập đề xuất. Việc triển khai cần chốt phiên bản tài liệu/phương pháp và quyền sử dụng bộ dữ liệu cụ thể. Tài liệu này không xác nhận phương pháp hiện tại đạt ISO 14083 và không đưa ra một hệ số mặc định thay cho dữ liệu thực tế.
