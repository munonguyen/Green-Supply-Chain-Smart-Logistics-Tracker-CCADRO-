# Phân lớp repository, validation và utils

Mẫu tham chiếu: [BookShop](https://github.com/munonguyen/BookShop/tree/536bb6b12b0348d1db2315795541a22ba38a074d).
Áp dụng constructor injection, Lombok, DTO/mapper, Bean Validation và method security theo trách nhiệm của từng lớp. Phần lưu trữ của Verdant dùng MySQL nên các truy vấn JDBC/JPA động có repository custom riêng.

## Hướng phụ thuộc

```mermaid
flowchart LR
    HTTP[Controller: binding và response] --> APP[Service: phân quyền đối tượng và điều phối]
    APP --> VAL[validation: quy tắc dữ liệu và nghiệp vụ dùng lại]
    APP --> REPO[repository: Spring Data và custom]
    VAL --> REPO
    REPO --> SQL[(MySQL)]
    APP --> UTIL[utils: chuyển đổi thuần]
    REPO --> UTIL
```

- Controller dùng `@Valid`, `@PreAuthorize`, gọi service và trả response. Không truy cập repository hoặc tự quyết định nghiệp vụ.
- Service giữ quyền sở hữu dữ liệu, thứ tự thao tác, transaction, quyết định trạng thái và kiểm tra số hàng bị cập nhật.
- `repository.custom/*RepositoryCustom` mô tả các thao tác lưu trữ theo tính năng; lớp `*Impl` có `@Repository` và constructor injection. SQL, Criteria, truy vấn phân trang và ánh xạ hàng SQL nằm tại đây.
- Spring Data giữ các truy vấn đơn giản, `@Query`, `@Lock` hoặc các phương thức tìm theo thuộc tính. Không tạo custom repository cho một thao tác CRUD đã đủ rõ.
- Repository nhận dữ liệu lọc đã xác định phạm vi, không nhận HTTP request hoặc tự suy luận role người gọi. Repository không phụ thuộc ngược vào service/controller.
- `validation` chứa các quy tắc dùng lại. DTO giữ constraint khai báo cho từng trường; validator nghiệp vụ kiểm tra trạng thái, quan hệ và điều kiện thao tác. Không gom các quy tắc khác nghiệp vụ vào một `CommonValidator`.
- `utils` chỉ chứa thao tác thuần: không truy vấn DB, gọi service, giữ transaction hay nhận dependency qua Spring.

## Những ranh giới phải giữ

1. `SELECT ... FOR UPDATE`, `SKIP LOCKED`, điều kiện `WHERE version = ?`, thứ tự cập nhật và số hàng bị ảnh hưởng giữ nguyên ý nghĩa. Repository tham gia transaction do service mở; không tự mở transaction mới cho mỗi câu SQL.
2. Ghi trạng thái và outbox/nhật ký nghiệp vụ tiếp tục dùng cùng transaction. Pool autocommit giới hạn của nhật ký quan sát thanh toán vẫn riêng biệt trong `repository.support.FinancialJournal`.
3. Kiểm tra owner/driver/hub/customer ở application service, trước khi gọi repository với ID đã giới hạn phạm vi. `@PreAuthorize` không thay thế kiểm tra quyền trên từng đối tượng.
4. Không đưa SQL ở service vào một hàm tổng quát như `repository.query(sql, args)`. Repository công khai thao tác cụ thể; các định danh SQL động phải đến từ allowlist nội bộ.
5. Tách lớp không thay đổi công thức carbon, đơn vị đo, cách ghi nhận nhiên liệu hoặc mức độ bảo đảm CO₂. Không dùng việc refactor làm bằng chứng độ chính xác đo lường.

## Phần dùng chung

- `pagination-core/validation/BatchSizeValidator`: kiểm tra giới hạn batch dùng chung cho truy vấn vận đơn/container, giữ thông báo lỗi của từng API.
- `pagination-core/utils/TextSearchUtils`: thay các bản sao thuật toán tìm kiếm văn bản trong service. Đây là thuật toán trong bộ nhớ, không phải Elasticsearch server.
- `database-core/utils/SqlValues`: ranh giới UUID, tham số JDBC và chuyển timestamp sang UTC instant.
- Các service giữ `validation` riêng theo nghiệp vụ; kiểm tra tồn tại tài xế dùng lại `AssetBusinessValidator`.
- `asset/utils/AssetTextUtils`: chuẩn hóa chuỗi rỗng cho các luồng container.
- `payment/utils/PaymentDocumentUtils`: escape HTML, tiền VND và thời gian Việt Nam dùng chung cho tài liệu thanh toán/hợp đồng.
- DTO và projection được tách khỏi class service khi repository cần trả về chúng.

## Cách kiểm tra

```bash
python -m unittest discover -s scripts/tests
mvn -f backend/pom.xml verify
```

Cần JDK 17, Maven và cấu hình kiểm thử MySQL/Redis/Kafka theo CI. Không coi test bị bỏ qua vì thiếu hạ tầng là đã nghiệm thu.

`ControllerBoundaryCheck.java` bảo vệ controller mỏng. `PersistenceBoundaryCheck.java` phân tích cú pháp Java để phát hiện persistence API/SQL ở ngoài repository, phụ thuộc ngược, package cũ và utils có dependency nghiệp vụ. Hai bộ kiểm tra có ca tự kiểm để tránh khớp nhầm comment hoặc bỏ sót kiểu viết fully qualified. Chúng hỗ trợ review; kiểm thử tích hợp vẫn cần thiết để xác minh transaction và hành vi SQL.

Xem [best practices và ranh giới sử dụng Mono](BEST_PRACTICES_MONO_VI.md) cho query criteria có kiểu và API health bất đồng bộ.
