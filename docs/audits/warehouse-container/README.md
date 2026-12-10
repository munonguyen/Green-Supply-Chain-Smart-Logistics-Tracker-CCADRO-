# Kiểm tra nghiệp vụ kho → danh sách hàng → container → giao nhận

**Kết luận: chưa đủ căn cứ để coi danh sách hàng trên container là danh sách xuất kho đã được xác thực.** Repo kho có lỗi làm sai tồn khi sửa phiếu xuất, thiếu tính nguyên tử giữa phiếu/lịch sử/tồn và có nguy cơ mất cập nhật khi hai giao dịch cùng xuất hàng. Verdant có các chốt kiểm soát container đáng giữ lại, nhưng chi tiết SKU đang có dữ liệu tự sinh và chưa liên kết với phân bổ tồn kho thực.

Đây là báo cáo phân tích và tái hiện lỗi; chưa thay đổi hành vi ứng dụng hoặc nối hai hệ thống bằng API.

## Phạm vi và bằng chứng

- Kho: `munonguyen/QuanLyKho-JDBC-`, nhánh `main`, commit `268fedad1b68e49cc104feb315c7d69971914155`. Cả ba nhánh `feature/access-control`, `feature/product-catalog`, `feature/warehouse-operations` đã nằm trong `main`.
- Vận tải: `codex/integrate-all-branches`, commit `72f7cc3f9127b1f0cf18f987ebaa8ddbac157965`.
- Dù tên repo có JDBC, phần code được kiểm tra dùng Spring MVC 5.0.2, Hibernate 5.2 và các DAO; không phải chỉ có JDBC trực tiếp.
- Đã chạy 8 ca Java với 20 file nguồn kho sao chép nguyên byte; gọi service thật với DAO fixture có kiểm soát. Đã chạy thêm 3 ca trên các service container thật với repository mock, 3 ca Node trên hàm chi tiết SKU thật, và các phép thử riêng trên MySQL 8.4.13.
- **Ca thử đạt nghĩa là tái hiện được hành vi/lỗi đã mô tả, không có nghĩa nghiệp vụ đã đạt nghiệm thu.** Chưa chạy toàn bộ ứng dụng MVC/Hibernate qua HTTP. Các phép thử SQL mô phỏng ranh giới transaction DAO quan sát được trong code; không thay thế kiểm thử tích hợp đầy đủ.
- Dữ liệu thử dùng DB riêng. Không nhập hàng, duyệt phiếu hoặc sửa tồn trên DB vận hành. Chưa kiểm đếm hàng vật lý ngoài thực địa.

Kết quả máy đọc được: [tổng hợp](evidence-summary.json), [MySQL](mysql-results.json), [hàm SKU](manifest-results.json). Ma trận nghiệm thu: [acceptance-matrix.csv](acceptance-matrix.csv).

## 1. Luồng hiện có trong repo kho

```mermaid
flowchart TD
 A[Người có quyền nhập hoặc xuất] --> B[Nhập mã phiếu, sản phẩm, số lượng, giá]
 B --> C[InvoiceValidator: mã, số lượng dương, giá, khoảng ngày]
 C --> D[InvoiceService.save hoặc update]
 D --> E[DAO ghi invoice — transaction riêng]
 E --> F[DAO ghi history — transaction riêng]
 F --> G[Đọc product_in_stock rồi cộng hoặc trừ]
 G --> H[DAO cập nhật tồn — transaction riêng]
 H --> I[Danh sách tồn và báo cáo]
 G -->|Lỗi hoặc xung đột| J[Phiếu và lịch sử trước đó có thể đã commit]
```

Những phần đã có: danh mục sản phẩm/nhóm hàng; phiếu nhập/xuất; lịch sử; tồn theo sản phẩm; quyền menu; phân trang; khóa ngoại và mã phiếu duy nhất. Bốn sản phẩm seed đều khớp công thức nhập trừ xuất ban đầu. MySQL 8.4 thực thi CHECK không cho tồn âm. Đây là nền tảng quản lý nhập–xuất đơn giản, chưa là WMS quản lý phân bổ hàng cho container. Các controller đang trả trang MVC/JSP; chưa có API allocation/release/manifest dùng để kết nối trực tiếp với Verdant. Trong phần code hai repo được kiểm tra, chưa có đường nối dữ liệu tồn giữa chúng.

## 2. Các lỗi kho đã tái hiện

| Mức | Tình huống | Đúng về nghiệp vụ | Hành vi quan sát |
| --- | --- | --- | --- |
| P0 | Tồn 68, phiếu xuất 12 sửa thành 20 | Tồn 60 | **76** |
| P0 | Tồn 68, phiếu xuất 12 sửa thành 5 | Tồn 75 | **61** |
| P0 | Chuyển phiếu xuất 12 từ SKU A sang B; tồn A=68, B=120 | Hoàn 12 vào A, xuất 12 khỏi B; A=80, B=108, hoặc cấm sửa SKU | Vẫn A=68, B=120 |
| P0 | Ghi tồn thất bại sau khi tạo phiếu | Cả nghiệp vụ rollback | Fixture ghi nhận phiếu và history trước khi lỗi tồn; phép thử SQL/MySQL xác nhận CHECK có thể chặn tồn trong khi hai bản ghi trước vẫn còn |
| P0 | Hai lần xuất cùng đọc tồn 120, mỗi lần xuất 80 | Chỉ một lần thành công; lần còn lại thiếu tồn | Mô phỏng stale-read/unversioned update trên MySQL cho tồn cuối **40** dù tổng xuất **160** |
| P1 | Sửa phiếu với cùng mã, ID=1000 | Không báo trùng chính phiếu đó | Validator báo trùng do so sánh tham chiếu `Integer` |
| P1 | Thiếu giá | Trả lỗi trường dữ liệu | Validator phát sinh `NullPointerException` |

Ca đối chứng nhập +10 rồi xuất 8 cho kết quả đúng 68 → 78 → 70. Lỗi nằm ở các nhánh sửa, lỗi giữa chừng và tranh chấp, không phải mọi phép nhập–xuất đều sai.

Nguyên nhân và vị trí:

- [InvoiceService.update](https://github.com/munonguyen/QuanLyKho-JDBC-/blob/268fedad1b68e49cc104feb315c7d69971914155/inventory-management/src/main/java/inventory/service/InvoiceService.java#L43) tạo `invoice2` chứa chênh lệch số lượng nhưng không gán `type`. Giá trị mặc định 0 bị [ProductInStockService.saveOrUpdate](https://github.com/munonguyen/QuanLyKho-JDBC-/blob/268fedad1b68e49cc104feb315c7d69971914155/inventory-management/src/main/java/inventory/service/ProductInStockService.java#L50) xử lý như cộng tồn. Khi đổi sản phẩm, service cũng không đảo tác động của phiếu cũ trên sản phẩm cũ.
- `InvoiceService` không bao toàn nghiệp vụ bằng transaction. [BaseDAOImpl](https://github.com/munonguyen/QuanLyKho-JDBC-/blob/268fedad1b68e49cc104feb315c7d69971914155/inventory-management/src/main/java/inventory/dao/BaseDAOImpl.java#L18) và các DAO có transaction riêng. Ghi phiếu → lịch sử → tồn không nguyên tử.
- Luồng đọc rồi `merge` tồn không có khóa hàng, cập nhật có điều kiện hoặc cột version thực tế. `optimistic-lock="version"` trong mapping không tự tạo được kiểm soát phiên bản nếu không có thuộc tính/cột version tương ứng.
- [InvoiceValidator](https://github.com/munonguyen/QuanLyKho-JDBC-/blob/268fedad1b68e49cc104feb315c7d69971914155/inventory-management/src/main/java/inventory/validate/InvoiceValidator.java#L40) không kiểm tra số lượng khả dụng; so sánh hai `Integer` bằng `!=`; kiểm tra giá rỗng rồi vẫn gọi `compareTo` trên null.
- [Schema](https://github.com/munonguyen/QuanLyKho-JDBC-/blob/268fedad1b68e49cc104feb315c7d69971914155/inventory-management/src/main/java/sql/00_schema.sql#L77) có CHECK chống tồn âm và unique sản phẩm trong bảng tồn — cần giữ. Tuy nhiên CHECK chỉ bảo vệ một câu cập nhật, không thay thế transaction nghiệp vụ hoặc reservation.

Các khoảng trống thiết kế: chưa có warehouse/location/owner, lô–hạn dùng, quy đổi đơn vị, đơn xuất nhiều dòng, lượng giữ chỗ, trạng thái pick/pack/load, liên kết phiếu xuất–vận đơn–container. `history` ghi số lượng cuối của lần sửa, không có invoice ID, người thao tác, before/after hoặc reversal rõ ràng nên không dùng được như sổ cái cộng/trừ để đối soát chắc chắn.

## 3. Đối chiếu với Verdant hiện tại

### Các chốt đang có

- [ContainerService.checkManifestAddition](https://github.com/munonguyen/Green-Supply-Chain-Smart-Logistics-Tracker-CCADRO-/blob/72f7cc3f9127b1f0cf18f987ebaa8ddbac157965/backend/asset-service/src/main/java/com/ccadro/asset/service/ContainerService.java#L161) khóa container, giới hạn trạng thái thêm hàng, kiểm tra mã vận đơn và yêu cầu cơ bản cho hàng lạnh.
- [ContainerControlService.complete](https://github.com/munonguyen/Green-Supply-Chain-Smart-Logistics-Tracker-CCADRO-/blob/72f7cc3f9127b1f0cf18f987ebaa8ddbac157965/backend/asset-service/src/main/java/com/ccadro/asset/service/ContainerControlService.java#L73) bắt xác nhận tuần tự, yêu cầu manifest hiện hành không rỗng, cộng tải khai báo so với tải container và lưu snapshot bằng chứng.
- [DispatchReservation](https://github.com/munonguyen/Green-Supply-Chain-Smart-Logistics-Tracker-CCADRO-/blob/72f7cc3f9127b1f0cf18f987ebaa8ddbac157965/backend/shipment-service/src/main/java/com/ccadro/shipment/saga/DispatchReservation.java#L19) khóa xe/tài xế, kiểm tra phân công và tải trọng vận đơn so với xe.
- [DriverTripAccess](https://github.com/munonguyen/Green-Supply-Chain-Smart-Logistics-Tracker-CCADRO-/blob/72f7cc3f9127b1f0cf18f987ebaa8ddbac157965/backend/tracking-service/src/main/java/com/ccadro/tracking/service/DriverTripAccess.java#L81) có kiểm tra bước DEPARTURE và điều kiện trước chuyến khi tài xế bắt đầu. Vì vậy không kết luận rằng hệ thống hoàn toàn thiếu chốt xuất bến.

### Những phần chưa chứng minh được danh sách hàng là đúng

| Mức | Phát hiện | Bằng chứng và tác động |
| --- | --- | --- |
| P0 | Chi tiết SKU tự sinh, có nhãn “Đã kiểm đếm” | [getManifestProducts](https://github.com/munonguyen/Green-Supply-Chain-Smart-Logistics-Tracker-CCADRO-/blob/72f7cc3f9127b1f0cf18f987ebaa8ddbac157965/frontend/src/systems/operations/features/containers/cargoProductCatalog.js#L376) dựng SKU, barcode, lô, quy cách và trạng thái từ số kiện/khối lượng tổng khi API không có chi tiết. Tái hiện bằng Node trên hàm thật. |
| P0 | Danh mục cố định có thể ghi đè sự thật của manifest | Với mã `WB-VSIP-8219-01`, đưa metadata 1 kiện/1 kg vào hàm lại nhận 3 dòng tổng **40 kiện/480 kg**. Đây là ca thử hàm, không khẳng định dữ liệu vận hành hiện tại đang lệch đúng mức đó. |
| P0 | Thiếu số liệu bị biến thành hàng có thật | Đầu vào 0 kiện/0 kg hoặc thiếu dữ liệu tạo ra 1 kiện/10 kg cùng lô và nhãn đã kiểm đếm. Không được dùng kết quả này để chốt tải hoặc xuất kho. |
| P0 | Chưa nối nguồn tồn với dòng hàng | [Manifest entity](https://github.com/munonguyen/Green-Supply-Chain-Smart-Logistics-Tracker-CCADRO-/blob/72f7cc3f9127b1f0cf18f987ebaa8ddbac157965/backend/asset-service/src/main/java/com/ccadro/asset/entity/ContainerCargoManifestItem.java) chỉ có dòng kiện/tổng kg; không có SKU kho, allocation, lot, đơn vị cơ sở hoặc phiếu xuất. DTO cũng không có `products`/`skuList`. Một mã kiện duy nhất không chứng minh đủ tồn hoặc hàng đã được bốc lên xe. |
| P0 | Thêm bị chặn sau chuẩn bị nhưng xóa/khôi phục không có chốt tương đương | [AssetService](https://github.com/munonguyen/Green-Supply-Chain-Smart-Logistics-Tracker-CCADRO-/blob/72f7cc3f9127b1f0cf18f987ebaa8ddbac157965/backend/asset-service/src/main/java/com/ccadro/asset/service/AssetService.java#L285) kiểm tra container khi tạo, nhưng delete/restore đi thẳng sang [ThirdPartyHandoverService](https://github.com/munonguyen/Green-Supply-Chain-Smart-Logistics-Tracker-CCADRO-/blob/72f7cc3f9127b1f0cf18f987ebaa8ddbac157965/backend/asset-service/src/main/java/com/ccadro/asset/service/ThirdPartyHandoverService.java#L162). Các method probe tái hiện việc thay đổi mà không đọc trạng thái kiểm soát; chưa thử bypass này qua toàn bộ HTTP khi container đã xuất bến. |
| P1 | Đồng bộ manifest chưa tách khỏi nhận hàng vật lý | [ingestContainerManifestToHub](https://github.com/munonguyen/Green-Supply-Chain-Smart-Logistics-Tracker-CCADRO-/blob/72f7cc3f9127b1f0cf18f987ebaa8ddbac157965/backend/asset-service/src/main/java/com/ccadro/asset/service/ThirdPartyHandoverService.java#L189) lấy mọi dòng theo container, gồm dòng xóa mềm/vận đơn cũ; có thể chuyển handover từ AWAITING_ARRIVAL sang AT_GATE_DOCKED chỉ khi nhận dữ liệu. Probe tái hiện cả hai. ASN/EDI không phải bằng chứng xe đã đến hoặc kho đã nhận đủ. |
| P1 | Hàng lạnh chưa được đối chiếu vùng nhiệt | Probe cho yêu cầu −18°C và +4°C cùng qua PREPARATION khi `isReefer=true`. Chưa có bằng chứng mô hình vùng nhiệt và kiểm tra dải tương thích, nên không thể suy ra một khoang lạnh đáp ứng cả hai. |
| P1 | Các phép kiểm tải chưa nối cùng một nguồn đo | Container control dùng tổng kg manifest; giữ xe dùng `shipment.cargoWeightTons`. Chưa thấy đối soát hai số này với nhau, khối lượng cân thực, tare/chèn lót, tải rơ-moóc/trục và thể tích. Hai phép kiểm độc lập có thể cùng đạt khi dữ liệu khai báo không thống nhất. Đây là khoảng trống đọc code, chưa phải ca HTTP đầy đủ. |

Các nhãn kiểm tra, snapshot và checkbox hiện có hữu ích để lưu trách nhiệm thao tác; chúng chưa xác nhận nguồn hàng, số lượng đã pick/loaded hoặc bằng chứng kiểm đếm từ kho.

## 4. Nguồn dữ liệu đúng phụ thuộc ai quản lý kho

**Kho khách hàng:** WMS/ERP của khách là nguồn tồn. Verdant nhận SKU/lô/đơn vị, mã đơn xuất, phiên bản và reservation/release reference có thể xác thực. Verdant chịu trách nhiệm đối chiếu hàng bàn giao và danh sách vận chuyển. Không tự dựng một bản tồn “thật” từ manifest hoặc hóa đơn.

**Kho Verdant quản lý:** cần module kho/sổ cái tồn làm nguồn chính, có tồn khả dụng, giữ chỗ, pick, staging, kiểm đếm và xuất hàng. Manifest chỉ lấy từ các allocation hợp lệ của module đó.

**Hỗ trợ cả hai:** mỗi kho/đơn xuất phải chỉ rõ `inventoryAuthority` và mã chủ hàng. Giữ một nguồn chính cho từng lượng tồn; tránh cả hai hệ thống cùng trừ/hoàn một nghiệp vụ. Báo cáo này thiết kế được cả hai hướng, không mặc định công ty vận tải sở hữu tồn của khách.

## 5. Flow đề xuất cho hàng được container đưa đi

```mermaid
flowchart TD
 A[Đơn xuất / vận đơn hợp lệ, xác định chủ hàng và nguồn tồn] --> B[Giữ lượng khả dụng theo SKU, lô, đơn vị và vị trí]
 B --> C[Pick đúng allocation, ghi chênh lệch]
 C --> D[Đưa vào staging, đóng kiện và gắn mã kiện]
 D --> E[Quét đối chiếu, cân và kiểm tình trạng thực tế]
 E --> F{Đủ hàng và điều kiện?}
 F -->|Thiếu / hỏng / sai lô| G[Lập chênh lệch; đổi allocation hoặc duyệt giao một phần]
 G --> B
 F -->|Đạt| H[Bốc lên đúng container; ghi số lượng loaded]
 H --> I[Chốt manifest phiên bản bất biến, seal và bằng chứng bàn giao]
 I --> J{Khớp allocation, tải, xe, tài xế, tuyến và kiểm định?}
 J -->|Không| K[Chặn xuất; sửa bằng phiên bản mới và kiểm lại]
 K --> E
 J -->|Có| L[Xác nhận gate-out / goods issue đúng một lần]
 L --> M[Kho ghi sổ và phát outbox; vận tải bắt đầu chuyến]
 M --> N[Kho đích nhận thực tế: kiểm seal, đếm, cân và tình trạng]
 N --> O{Khớp manifest đã chốt?}
 O -->|Có| P[Nhận đủ / ePOD / hoàn tất]
 O -->|Không| Q[Nhận từng phần, lập thiếu/hỏng/dư, xử lý trả hàng hoặc khiếu nại]
```

Flow này chọn **gate-out là mốc goods issue** để mô tả rõ. Nếu doanh nghiệp chọn bàn giao lúc bốc hàng làm mốc xuất tồn thì phải cấu hình nhất quán và đổi sự kiện ghi sổ tương ứng; không trừ tồn ở cả bốc hàng và gate-out.

Trước goods issue, hàng đã pick/loaded vẫn nằm trong allocation chưa giải phóng để không bị bán/giữ chỗ lần nữa. Chuyển vị trí từ kệ sang staging không tự biến thành đã xuất khỏi kho. Sau xuất, hủy chuyến/đổi xe phải có quy trình dỡ/nhận lại với bằng chứng và bút toán hoàn; không chỉ đổi status hoặc cộng tồn trở lại bằng một nút hủy.

## 6. Các bất biến cần triển khai

1. `available = onHand - allocated - qualityHold`, các nhóm giữ hàng không cộng trùng. Chỉ allocate khi available đủ; khóa/cập nhật có điều kiện trong cùng transaction và kiểm số dòng ảnh hưởng.
2. Đơn vị chuẩn hóa trước tính tồn: chai, thùng, kiện, kg là các đại lượng khác nhau. Số kiện không được mặc định là số SKU hoặc số đơn vị sản phẩm. Lưu hệ số quy đổi theo phiên bản bao gói; chỉ cho số lẻ khi đơn vị cho phép.
3. Mỗi manifest line trỏ đúng owner, warehouse, product, lot, base unit và allocation/release line; không dựa vào tên hàng hoặc mã tự sinh. Áp dụng hạn dùng/FEFO hoặc FIFO theo chính sách mặt hàng.
4. Lượng `picked`, `packed`, `loaded`, `issued`, `received`, `damaged`, `returned` được ghi riêng. Thiếu hàng/giao một phần cần quyết định có căn cứ; lượng issued của manifest hiện hành phải khớp lượng được release và loaded.
5. Chốt manifest version/hash gắn vận đơn, container, xe, seal và lần kiểm đếm. Thay đổi sau chốt phải tạo revision và làm hết hiệu lực các xác nhận phụ thuộc; không delete/restore âm thầm.
6. Đối chiếu tải bằng cùng nguồn cân: payload xe/container, tare, pallet/chèn lót, tổng trọng lượng và yêu cầu thể tích/nhiệt. Khối lượng là phép đo có nguồn và sai số, không lấy mặc định 10 kg hoặc coi tổng chia tỷ lệ là đã cân.
7. Ghi phiếu, dòng phiếu, tồn/reservation, movement và outbox trong cùng transaction. Với kho ngoài, dùng API có idempotency key và outbox/inbox; không giả định có transaction chung giữa DB khách và DB vận tải.
8. `sourceEventId + allocationLineId + movementType` hoặc khóa nghiệp vụ tương đương chống ghi sổ hai lần. Retry phải trả cùng kết quả, không nhân đôi xuất/hoàn tồn. Cạnh tranh phải có ca kiểm thử độc lập.
9. Người thao tác, thời điểm, source reference, before/after, lý do/reversal và trace ID phải truy được. Quyền nhận, pick và xuất có thể là permission trong các nhóm role hiện có; không cần tăng số role tùy tiện.
10. Sổ kho, manifest đã chốt và nhận hàng đích có thể đối soát; đồng bộ ASN không làm phát sinh nhận hàng vật lý. Sai lệch phải tồn tại như một nghiệp vụ, không bị tự sửa thành “đã đủ”.

## 7. Thứ tự xử lý

- **P0 — dữ liệu có thể sai ngay:** sửa chiều/delta của phiếu xuất và chặn đổi SKU/loại trên phiếu đã ghi sổ; đưa toàn bộ nghiệp vụ kho vào transaction; khóa/cập nhật tồn có điều kiện; bỏ SKU/lô/nhãn kiểm đếm tự sinh; bịt delete/restore manifest sau chốt.
- **P0 — kết nối nguồn tồn:** thống nhất kho khách hoặc kho nội bộ, bổ sung allocation/release reference và manifest line thật. Chỉ trạng thái đã đối chiếu mới được dùng chốt xuất.
- **P1 — vận hành thực tế:** các mốc pick/pack/load/gate-out, revision manifest, khác biệt số lượng, đơn vị/lô/hạn, cân thực, vùng nhiệt, nhận đích/hoàn hàng và retry/outbox.
- **Nghiệm thu:** chạy ma trận kèm theo ở service/API/DB với hai người dùng đồng thời và dữ liệu thật được cho phép. Chỉ chốt “đúng nghiệp vụ” sau khi các ca P0 đạt và đối soát được từng dòng nguồn → kho → container → nhận đích.

## 8. Danh sách hàng và trách nhiệm theo role

Danh sách để chốt xuất nên có: chủ hàng/kho nguồn; mã đơn xuất và release/allocation; SKU thật; lô/hạn; đơn vị cơ sở và quy cách kiện; lượng planned/allocated/picked/loaded/issued; kg cân thực và nguồn cân; container/manifest version/seal; người kiểm đếm và thời điểm; thiếu/hỏng/đổi lô còn mở. Các trường chưa có bằng chứng hiển thị “chưa xác minh”, không tự điền bằng công thức chia tổng.

| Nhóm role hiện có | Trách nhiệm trong flow đề xuất |
| --- | --- |
| CUSTOMER | Gửi đơn hàng/packing list và nguồn release từ kho mình; xác nhận chênh lệch/giao một phần thuộc quyền chủ hàng |
| OPERATOR với permission kho | Nhận, giữ hàng, pick/pack, staging, kiểm đếm và ghi xuất trong phạm vi được giao |
| OPERATOR với permission điều phối | Chọn xe/container và tuyến, đối soát manifest đã chốt với giấy tờ; không tự sửa sổ kho đã ghi nhận |
| DRIVER | Nhận đúng container/seal/hàng được giao, ghi chênh lệch bàn giao; không sửa tồn/SKU hoặc tự tạo trạng thái đã kiểm đếm của kho |
| OPERATOR tại kho/hub đích | Xác nhận đến và nhận thực tế, thiếu/hỏng/dư theo từng dòng; ASN chỉ là thông báo trước |
| ADMIN / người giám sát được cấp quyền | Cấu hình kho/đơn vị/quyền, xử lý điều chỉnh có audit; không ghi đè âm thầm ledger và manifest đã chốt |

Nếu không tích hợp WMS của khách, Verdant vẫn có thể xác nhận **danh sách thực nhận để vận chuyển** bằng quét/đếm/cân và bàn giao hai bên. Khi đó phải nói đúng phạm vi: đã đối chiếu hàng bàn giao, chưa xác nhận toàn bộ tồn trong kho của khách.


Implementation follow-up: [warehouse workflow, controls and verification](../../workflows/warehouse/README.md). The findings above describe the pinned source versions audited before the corrective implementation.
