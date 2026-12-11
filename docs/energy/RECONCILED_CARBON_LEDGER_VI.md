# Quyết toán carbon từ năng lượng đã đối soát — phiên bản 1

## Hành vi sau thay đổi

`POST_TRIP_ACCOUNTING` đọc sổ năng lượng hiện hành. Chưa có sổ được công bố thì trả `BLOCKED`, không tự chuyển sang tấn-km. `POST_TRIP_ESTIMATE` và `PLANNING` là ước tính, cần khai báo rõ km rỗng và đúng một hệ số khoảng cách hợp lệ. Các dòng `POST_TRIP_ACCOUNTING` cũ được hiển thị là ước tính lịch sử; không đưa vào báo cáo đo lường mới.

1. Điều hành/tài xế ghi nhận giao hàng tại `POST /api/v1/carbon/pod`. API kiểm tra chuyến–đơn hàng và quyền sở hữu chuyến của tài xế. ePOD chỉ lưu chứng cứ giao hàng (`DELIVERY_DECLARED`), không xác nhận GPS, không tính carbon, không tự đóng chuyến. Gửi lại bị từ chối theo cơ chế chống trùng hiện có.
2. Tiếp tục thu thập chặng rỗng/quay về, chờ, PTO và phụ trợ thuộc chu kỳ. Kết thúc **toàn bộ** chuyến bằng Tracking `/trips/{id}/complete` riêng.
3. Nộp quan sát nhiên liệu qua `/carbon/energy/observations` và duyệt độc lập qua `/observations/{id}/review`. Giữ nguyên cân bằng bồn: đầu + nạp − cuối − tháo. CAN dùng hiệu bộ đếm; không cộng nhiên liệu nạp vào. Reset/âm bị từ chối, cần đối soát nguồn trước.
4. Nộp bảng chặng phủ kín khoảng đo, không thiếu/chồng thời gian. Tổng km khớp GPS trong `max(5%, 100m)`. Mốc phép đo lệch bắt đầu/kết thúc chuyến tối đa 120 giây, cùng quy tắc Energy hiện có. Đây là dung sai kiểm tra nhất quán, **không phải độ chính xác CO₂e**. Bảng chặng và nguồn năng lượng phải có hai mốc đo giống nhau.
5. Đăng ký hệ số có nguồn, mã, phiên bản, SHA-256 của tài liệu nguồn, nước, năm hoạt động, loại pha trộn, đơn vị, ranh giới năng lượng, hiệu lực và căn cứ GWP/phạm vi khí nếu có CO₂e. Người khác duyệt. Không nhập sẵn hệ số sản xuất; không tự dùng hệ số EPA trong màn hình Energy làm hệ số quyết toán. Mã + phiên bản không được tái sử dụng, kể cả khi phiên bản cũ bị từ chối.
6. ESG auditor/admin chọn **ID phiên bản** cụ thể, căn cứ phạm vi phụ trợ và công bố sổ. Được giữ TTW CO₂ riêng khi CO₂e hoặc WTT chưa đủ. `totalCo2eKg` của API chính chỉ có khi đủ WTW CO₂e.
7. Xuất snapshot WTW gồm nguồn, kết quả, phân bổ và mã băm. Dòng thiếu thành phần hoặc chứng từ đã thay đổi bị loại, có danh sách lý do. Không xuất tổng 0 giả khi chưa có dòng đủ điều kiện.

Màn hình carbon của chuyến có bảng thành phần, chặng rỗng, nguồn và phiên bản; điều hành nộp chặng, auditor duyệt/công bố. Đăng ký hệ số và công tơ điện hiện qua API bên dưới. Màn hình Energy tiếp tục có chỉ số tham khảo TTW CO₂ theo bộ hệ số riêng; sổ quyết toán dùng hệ số được duyệt và hiển thị nguồn của nó.

## Phạm vi và phân bổ

Phương pháp `RECONCILED_ENERGY_V1` nhân năng lượng tiêu thụ đã duyệt với từng thành phần hệ số, làm tròn mỗi thành phần đến 8 chữ số thập phân kg, HALF_UP. Tổng cộng các thành phần sau làm tròn. Không suy CO₂e từ CO₂ hoặc giả định thành phần thiếu bằng 0. Không chia một hệ số WTW thành TTW/WTT bằng tỷ lệ tùy ý.

Phiên bản này chỉ nhận `SINGLE_SHIPMENT_WHOLE_INTERVAL_V1`: toàn bộ chu kỳ đã khai báo thuộc đơn hàng chính của chuyến, phân bổ 100% cả có tải, rỗng và chờ. `LOADED` có tải > 0; `EMPTY` có tải = 0; `IDLE`/`PTO` đứng tại chỗ có km = 0. Khoảng đo toàn chu kỳ đã bao gồm chặng rỗng nên **không cộng thêm kg/km rỗng**. Hai chuyến cùng xe có khoảng thời gian hạch toán chồng nhau bị chặn, kể cả chốt đồng thời.

Phụ trợ phải được khai báo:

- `NONE_DECLARED`: không sử dụng trong khoảng đo; không được có lượng phụ trợ > 0.
- `INCLUDED_IN_MAIN`: đã nằm trong bộ đếm chính; không nhận thêm hệ số phụ trợ, không cộng số đo phụ lần nữa.
- `SEPARATELY_METERED`: cần số đo phụ riêng từ quan sát Energy, hệ số riêng, loại nhiên liệu và loại pha trộn phụ riêng. Người duyệt chịu trách nhiệm đối chiếu đường cấp nhiên liệu và phạm vi bộ đếm trong `scopeEvidenceReference`.

ICE hiện hỗ trợ diesel/xăng và `LITER` / `TANK_CONSUMED`. Xe điện dùng **bộ đếm năng lượng điện ròng đã tiêu thụ trên xe**, `KWH` / `ONBOARD_NET_CONSUMED_ELECTRICITY`; không coi hóa đơn sạc, số điện mua hay SOC là tiêu thụ. Cần ID công tơ, tham chiếu hiệu chuẩn và khoảng hiệu lực bao phủ phép đo. Hệ số điện phải được quy về **cùng ranh giới năng lượng**, có căn cứ cho tổn thất sạc/cấp điện thuộc phạm vi. Không tự nhân hệ số điện lưới tại điểm phát với kWh từ pin mà bỏ qua khác biệt ranh giới. TTW điện bằng 0 chỉ khi hệ số đã duyệt khai báo 0; WTT vẫn cần nguồn điện phù hợp.

Chưa nhận đa đơn chung xe, hybrid, chuyến vượt năm cần hai bộ hệ số, hoặc tách khoảng đo qua reset. Cần phương pháp/phân bổ riêng trước khi chốt các trường hợp này. Phạm vi hiện tại gồm vận hành xe và năng lượng đã khai báo; không bao gồm sản xuất xe hay năng lượng kho.

## Sổ bất biến và tính lại

Migration `backend/db/mysql/V008__reconciled_carbon_ledger.sql` thêm:

| Bảng | Nội dung |
|---|---|
| `carbon_evidence_revision` | Bản nguồn FACTOR/OPERATIONS/ELECTRICITY; nội dung bất biến, duyệt độc lập, thay thế/thu hồi |
| `carbon_ledger_run` | Bản chốt theo chuyến, số phiên bản, liên kết bản trước, snapshot nguồn/kết quả, hash, người công bố |
| `carbon_current_ledger` | Con trỏ đến bản hiện hành; lịch sử không bị ghi đè |
| `carbon_ledger_report` | Snapshot báo cáo bất biến, hash nội dung và người xuất |

JSON mới lưu dưới dạng văn bản UTF-8 chính xác, có kiểm tra `JSON_VALID`, tránh thay đổi số thập phân do chuẩn hóa JSON của DB. Hash của nguồn, đầu vào sổ và báo cáo được kiểm tra thêm bằng trigger khi INSERT. Trigger cấm sửa/xóa nội dung và cấm chuyển trạng thái tùy ý. Kiểm soát này không thay thế quản trị quyền DBA, backup hay ký số bên ngoài.

Hàm `MeasuredLedgerService.encode` là quy tắc chuẩn hóa **của phiên bản phương pháp này**, không tuyên bố RFC 8785: sắp khóa đối tượng tăng dần, giữ thứ tự mảng, chuẩn hóa số thập phân bỏ số 0 cuối, thời gian UTC, JSON Jackson không khoảng trắng. `dataset_hash` băm chuỗi đầu vào được lưu; `content_hash` báo cáo băm chính chuỗi snapshot được lưu. Hash tài liệu nguồn do người nộp cung cấp phải được người duyệt kiểm tra với tài liệu gốc.

`GET /ledger/runs/{id}/replay` đọc snapshot đã lưu, tính lại lượng khí và km rỗng/phân bổ mà không tra hệ số hiện tại; trả `datasetHashMatches`, `amountsMatch`, `legsMatch`, `allocationMatches`, `reproducible`. Tái lập kết quả phần mềm không chứng minh thiết bị đo đúng.

Chốt sổ khóa chuyến và xe, dùng `expectedVersion`. Gửi lại cùng dữ liệu đang hợp lệ trả cùng bản, không tạo thêm phiên bản; dữ liệu khác với phiên bản cũ trả 409. Nguồn bị thay thế/thu hồi, hoặc chuyến/nhiên liệu xe thay đổi làm bản hiện hành thành `STALE_EVIDENCE`, `eligibleAmounts=null`. Kết quả lịch sử vẫn nằm trong `output` để kiểm toán, không được dùng thay `eligibleAmounts` cho số hiện hành. Cần công bố phiên bản mới.

Báo cáo được chụp trong transaction REPEATABLE READ. Báo cáo cũ là chứng từ **tại thời điểm xuất**, không phải chứng nhận rằng nguồn của nó vẫn hợp lệ hôm nay. Báo cáo mới kiểm tra trạng thái nguồn lại. `/carbon/reports/export` chuyển sang metadata của snapshot JSON, trả `ledgerReportId` trong `filterParamsJson`; tải nội dung bằng `/ledger/reports/{id}`. API không còn sinh CSV giả từ tổng danh mục.

## API vận hành

Tiền tố `/api/v1/carbon/ledger`. Qua Gateway dùng Bearer JWT. Các header `X-Auth-*` do Gateway xác thực và chèn, không tin header từ trình duyệt. Chỉ dùng header trực tiếp với service loopback trong lab cô lập.

| API | Quyền |
|---|---|
| `POST /factors` | ADMIN/ESG_AUDITOR; bản chờ duyệt |
| `POST /trips/{tripId}/operations` | ADMIN/OPERATOR/DISPATCHER |
| `POST /trips/{tripId}/electricity` | ADMIN/OPERATOR/DISPATCHER; chỉ xe ELECTRIC |
| `POST /evidence/{id}/review` | ADMIN/ESG_AUDITOR; `approve`, `evidenceReference`; khác người nộp, không phân biệt hoa thường |
| `POST /evidence/{id}/withdraw` | ADMIN/ESG_AUDITOR; ghi actor sự kiện thu hồi |
| `GET /evidence?tripId=...` | Điều hành/an toàn/auditor; tối đa 200 bản mới nhất, gồm danh mục hệ số |
| `GET /evidence/{id}` | Cùng nhóm đọc; dùng ID để truy cập bản cũ ngoài danh sách 200 |
| `POST /trips/{tripId}/publish` | ADMIN/ESG_AUDITOR |
| `GET /trips/{tripId}`, `/runs/{id}`, `/runs/{id}/replay` | Điều hành/an toàn/auditor |
| `POST /reports`, `GET /reports/{id}` | Xuất: ADMIN/ESG_AUDITOR; đọc: điều hành/an toàn/auditor |

Ví dụ **cấu trúc** yêu cầu công bố (UUID bên dưới là ví dụ, phải thay bằng chứng từ thật đã duyệt):

```json
{
  "operationsId": "00000000-0000-0000-0000-000000000001",
  "fuelObservationId": "00000000-0000-0000-0000-000000000002",
  "electricityObservationId": null,
  "mainFactorId": "00000000-0000-0000-0000-000000000003",
  "auxiliaryFactorId": null,
  "auxiliaryCoverage": "INCLUDED_IN_MAIN",
  "auxiliaryFuelType": null,
  "auxiliaryFuelBlend": null,
  "scopeEvidenceReference": "Tham chiếu sơ đồ bộ đếm, phép đo và đối soát toàn chu kỳ",
  "country": "VN",
  "fuelBlend": "Mã pha trộn thực tế đúng chứng từ và hệ số",
  "expectedVersion": 0
}
```

Schema đầy đủ và ràng buộc: `LedgerDtos.java`. Giá trị số hệ số phải lấy từ bộ dữ liệu phù hợp và được duyệt. Bộ kiểm thử dùng hệ số tổng hợp có nhãn TEST_ONLY, không được dùng cho sản xuất.

## Triển khai và kiểm chứng

Áp dụng Flyway V008 trước khi chạy bản Carbon mới, giữ V001–V007 nguyên checksum. Sao lưu và thử phục hồi theo quy trình DB hiện có. Không xóa sổ để rollback; nếu cần rollback ứng dụng, tạm ngừng công bố/exports mới, giữ nguyên bảng và chứng từ. App cũ không hiểu quy tắc quyết toán mới nên không được dùng lại đường báo cáo cũ như số đo thực.

Thử thêm ứng dụng đã đóng gói qua HTTP bằng `infra/carbon/run-ledger-http-smoke.py` và `ledger-http-smoke.py`: ePOD, cân bằng bồn, duyệt độc lập, chốt sổ, API chính, report/JPA và tính lại sau thu hồi. Script chỉ nhận service loopback và schema `carbon_ledger_test_*`, dùng header test tin cậy; thao tác hoàn tất Tracking được mô phỏng bằng SQL trong fixture. Đây không phải kiểm thử thiết bị hay IAM/Gateway thực. Runner luôn dừng đúng JVM do nó tạo.

CI `.github/workflows/carbon-ledger.yml` dựng MySQL 8.4 riêng, chạy tám migration, bật kiểm thử MySQL bắt buộc qua `CARBON_LEDGER_TEST_URL`, kiểm thử Gateway với Redis thật và lint/test/build frontend. Test DB chỉ bật khi tên schema khớp `carbon_ledger_test_*`; không dùng DB sản xuất. Các test tạo bản mới, không xóa chứng từ lịch sử.

```bash
MYSQL_PASSWORD="$ISOLATED_DB_PASSWORD" mvn -B -N -f backend/pom.xml flyway:migrate \
  -DMYSQL_DATABASE=carbon_ledger_test_ci -DMYSQL_USER=root
CARBON_LEDGER_TEST_URL='jdbc:mysql://127.0.0.1:3306/carbon_ledger_test_ci?connectionTimeZone=UTC&useAffectedRows=true&treatMysqlDatetimeAsTimestamp=true' \
CARBON_LEDGER_TEST_USER=root CARBON_LEDGER_TEST_PASSWORD="$ISOLATED_DB_PASSWORD" \
  mvn -B -f backend/pom.xml -pl carbon-service,api-gateway -am verify
```

## Các việc cần dữ liệu/thiết bị tiếp theo

P0 đã nối nguồn đã đối soát với quyết toán và sửa nghĩa ePOD/chạy rỗng. Một phần nền tảng P2 đã có: phiên bản hệ số, TTW/WTT, điện/phụ trợ, snapshot và bảo toàn phân bổ một đơn.

P1 còn kết nối CAN/FMS/công tơ thực, danh mục thiết bị–hiệu chuẩn được xác minh, xác thực gói tin, chống trùng/mất, reset, thời gian, kiểm tra GPS, điều kiện quy đổi thể tích nhiên liệu/nhiệt độ/tỷ trọng khi hệ số yêu cầu và lưu trữ chứng từ nguồn có quyền truy cập/bất biến. Tham chiếu thiết bị/hiệu chuẩn người dùng nhập hiện chưa được xác thực tự động.

P2 còn phân bổ đa đơn/nhiều điểm giao theo tải và chính sách chặng rỗng có căn cứ; hybrid; nhiều khoảng đo/hệ số theo năm; hợp đồng dữ liệu hệ số có quyền sử dụng và đối chiếu phạm vi nguồn. Baseline hiện chưa tương đồng về phạm vi nên không công bố phần trăm giảm phát thải đo được.

P3 cần pilot 10–20 xe đại diện, đối chứng độc lập, đánh giá sai số năng lượng, hệ số và phân bổ riêng. Chưa có dữ liệu thực địa/thiết bị được cấp cho công việc này, nên chưa xác nhận mức chính xác CO₂e hoặc tuân thủ ISO 14083/GLEC. Xem bản kiến trúc đi kèm để chuẩn bị nghiệm thu.


Lệnh smoke sau khi đã migrate DB thử và build JAR (cần `pymysql==1.1.2` và driver xác thực tương ứng trong Python):

```bash
CARBON_SMOKE_DB=carbon_ledger_test_ci CARBON_SMOKE_DB_PASSWORD="$ISOLATED_DB_PASSWORD" \
  python3 infra/carbon/run-ledger-http-smoke.py
```
