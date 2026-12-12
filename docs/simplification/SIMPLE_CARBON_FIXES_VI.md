# Sửa quy trình giao hàng và CO₂ cho bản intern

Giữ toàn bộ danh sách service của PR #5 và bốn vai trò trung tâm. Không thêm service, Kafka hoặc ledger production. Các service vẫn dùng schema MySQL chung của dự án hiện tại; đây chưa phải thiết kế mỗi service có DB riêng.

## Luồng đã sửa

1. Khách tạo đơn; Điều hành lập/chọn tuyến và gán xe/tài xế.
2. Tài xế làm checklist và xuất phát: `SCHEDULED → EN_ROUTE`.
3. Tài xế xác nhận giao đúng vận đơn/chuyến. Nếu có container thì bàn giao container trước. ePOD chuyển `EN_ROUTE → DELIVERED`; Shipment cũng DELIVERED. Xe/tài xế còn bận cho đến khi kết thúc cả chu kỳ; GPS và danh sách đội xe vẫn theo dõi chặng rỗng về.
4. Sau chặng quay về, nhập tổng km và km rỗng: `DELIVERED → COMPLETED`; Shipment cũng COMPLETED. GPS tích lũy và km khai báo lưu riêng. Km hoàn tất không được tự ghi đè; gửi lại cùng số liệu là idempotent. Sai sót km đã đóng cần quy trình sửa có kiểm soát riêng, chưa có trong MVP.
5. Khai lít nhiên liệu thực sự đã tiêu thụ của **toàn chu kỳ**, gồm chạy rỗng/chờ/phụ trợ nếu dùng chung. Ghi căn cứ. Nhiên liệu mua thêm không phải lượng tiêu thụ.
6. Carbon lấy nhiên liệu/xe/tải hàng/km từ chuyến và dữ liệu khai báo, không nhận số đo GPS hoặc tải trọng mặc định từ giao diện.
7. Lưu kết quả và hệ số; báo cáo lấy một phiên bản hiện hành/chuyến, theo tháng kết thúc chuyến UTC. Sửa lượng nhiên liệu tạo phiên bản mới và thay thế số cũ trong tổng.

## Phạm vi CO₂

```text
CO₂ TTW ước tính (kg) = dầu diesel tiêu thụ khai báo (L) × hệ số (kg CO₂/L)
hệ số tham khảo = 10,21 / 3,785411784
100 L → 269,7197 kg CO₂ TTW (269,720 kg khi làm tròn ba chữ số)
```

Nguồn/phiên bản EPA 2025 được lưu cùng từng kết quả. Kết quả mang nhãn **“Ước tính CO₂ từ nhiên liệu khai báo”**, `FUEL_DECLARED / DECLARED_INPUT / TTW_CO2`. Không ghi kết quả này vào trường CO₂e WTW. Chưa xác minh phù hợp từng lô dầu/pha trộn tại Việt Nam, chưa đo khí thải trực tiếp và chưa có mức sai số thực địa.

MVP hỗ trợ diesel. Nhiên liệu khác tạo phiên bản BLOCKED và bỏ số cũ khỏi báo cáo hiện hành. Dữ liệu request không hợp lệ bị từ chối, không được coi là một bản điều chỉnh đã chấp nhận; bản hợp lệ cuối vẫn giữ trong lịch sử/báo cáo. Giao diện hiển thị lỗi rõ và không hiển thị một kết quả mới giả.

Phép tính PLANNING vẫn là ước tính theo quãng đường/tải trọng. Nó đòi metadata nhiên liệu/Euro khớp duy nhất một hệ số hợp lệ, không tự chọn hệ số đầu tiên. Km rỗng phải nằm trong tổng km; phần có tải = tổng − rỗng. Planning và kết quả lịch sử theo tấn-km không được cộng vào báo cáo nhiên liệu TTW mới.

Luồng Energy nâng cao được giữ riêng. OPERATOR có thể thẩm định nhưng vẫn không được tự duyệt số liệu của mình. Không cần triển khai luồng đó để demo phép tính nhiên liệu khai báo.

## Quyền và dữ liệu

- Khách chỉ xem carbon của đơn mình; không đọc được báo cáo tổng hợp/paged report của cả đội xe.
- Tài xế chỉ nộp ePOD/tính carbon cho chuyến được giao. Trip và Shipment phải khớp; không giao hoặc đóng chuyến chưa chạy.
- ePOD ghi `DRIVER_DECLARED` khi có km khai báo, `NOT_RECORDED` khi chưa có. Không tự gắn nhãn GPS_ACTUAL.
- Khóa hàng Trip trong transaction để serialize ePOD/hoàn tất/tính lại. Xung đột DB có phản hồi 409 để tải lại. Việc giao hàng không tự giải phóng xe/tài xế.
- Các quyền cũ chỉ được giữ theo chính sách đã có; không tự đổi profile cũ thành role có quyền cao hơn.

## Giao diện

Khoang lái có mục Chuyến xe: chọn chuyến thật, checklist, người nhận, đóng chu kỳ, nhiên liệu/căn cứ. Không cần container demo để mở luồng này. Khi đóng chuyến thành công nhưng Carbon lỗi, thông báo cho phép gửi lại nhiên liệu; không đóng lại hoặc giả thành công.

Portal khách dùng `/carbon/my-summary`, xác định phạm vi bằng username đã xác thực; tham số customerId từ client không đổi được chủ dữ liệu. Portal thật không hiển thị mức giảm/chứng nhận từ các chỉ số mô hình cũ.

`/reports/carbon`: tổng theo tháng và các chuyến/phương pháp/hệ số. Tháng không có kết quả được ghi “Chưa có kết quả nhiên liệu hợp lệ”, không mô tả cả đội xe phát thải 0. `/trips/:id/carbon` hiển thị kết quả hiện hành và lịch sử.

## Cập nhật dữ liệu trước khi chạy JAR

Áp dụng migration **V008__simple_declared_carbon.sql** bằng quy trình Flyway hiện có trước khi chạy các JAR mới. Cập nhật đồng bộ Asset, Tracking, Carbon và frontend sau migration; không chạy lẫn writer cũ/mới. Migration thêm cột, cho phép km POD chưa ghi nhận và giữ dữ liệu cũ; không chuyển các kết quả khoảng cách cũ thành nhiên liệu đo được. Không sửa checksum V001–V007. V008 này thuộc nhánh đơn giản; không áp dụng đồng thời V008 ledger production ở PR #3.

Rollback ứng dụng cần giữ các cột/lịch sử đã thêm, dừng ghi nếu phiên bản cũ không hiểu trạng thái DELIVERED; không tự xóa dữ liệu để rollback.

## Kiểm tra

- Unit/JPA-contract: Carbon, Tracking và các module phụ thuộc.
- Frontend: kiểm tra đóng chuyến rồi tính nhiên liệu, lỗi/retry, ePOD tách đóng chuyến, tháng trống/lỗi báo cáo.
- `scripts/verify-simple-carbon.py`: chạy 7 JAR thật, IAM, MySQL/Redis; tạo schema thử riêng, OSRM replay và dữ liệu tổng hợp. Kiểm tra quyền, metadata, trạng thái, chặng rỗng, 100 L diesel, sửa nguồn, đồng thời và báo cáo. Nó dừng đúng JVM tự tạo và giữ DB thử riêng.

```bash
mvn -B -f backend/pom.xml -pl identity-service,asset-service,shipment-service,routing-service,tracking-service,carbon-service,api-gateway -am verify
python3 -m venv .venv
.venv/bin/pip install -r scripts/workflow-test-requirements.txt
E2E_MYSQL_ROOT_PASSWORD='mật-khẩu-MySQL-thử' .venv/bin/python scripts/verify-simple-carbon.py
npm --prefix frontend run lint
npm --prefix frontend test
npm --prefix frontend run build
```

Script cần MySQL thử loopback trong container `ccadro-audit-mysql` (hoặc `E2E_MYSQL_CONTAINER`), Redis loopback 6379 và các cổng fixture rảnh. Không dùng trên DB vận hành. CI chạy lại từ nguồn và upload bằng chứng mới theo SHA. Đây là kiểm tra phần mềm, không phải kiểm chứng độ chính xác CO₂ ngoài thực địa.

## Kết quả cục bộ

- Reactor 7 app/thư viện: 258 trường hợp, 244 pass, 14 opt-in skip (Asset/MySQL 11, database-core/MySQL 2, Gateway/Redis 1). Tracking đã chạy lại sau khi thêm trạng thái DELIVERED cho GPS/fleet. Không failure/error.
- 81/81 checkpoint HTTP trên 7 JVM thật, gồm cả bàn giao container, giữ/giải phóng nguồn lực đúng mốc, GPS chặng rỗng về, sai quyền và sửa nguồn bị BLOCKED.
- Frontend: 271/271 test, lint và build pass. CI kiểm tra lại trên commit cuối.
- SQL upgrade V007 → V008 trên fixture audit cũ: giữ nguyên ID/phiên bản/trạng thái/số phát thải đã có. Không phải thao tác lên dữ liệu vận hành.
- Bằng chứng JSON được tạo lại và upload theo lượt CI, không commit một file pass cũ để kế thừa kết quả.
