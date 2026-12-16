# Clean code và phân quyền trên các service còn lại

Mở rộng đợt refactor Identity sang **Asset, Shipment, Routing, Tracking, Carbon, Incident, Notification, Payment, Hub Shipper và Chat**. Giữ microservices, MySQL và năm role nghiệp vụ; không thêm service triển khai mới. Gateway và Eureka cùng dùng quy tắc format/import Java.

Tham chiếu cấu trúc và annotation từ [BookShop](https://github.com/munonguyen/BookShop/tree/536bb6b12b0348d1db2315795541a22ba38a074d): constructor injection qua `@RequiredArgsConstructor`, `@FieldDefaults`, DTO/MapStruct hiện có, `@Valid`, `@PreAuthorize`, transaction ở service và Spotless/Palantir. Không sao chép decoder chỉ parse JWT mà không kiểm chứng chữ ký.

## Cách đọc luồng sau refactor

```text
Gateway: kiểm chứng phiên + chặn role theo route
  → service AuthenticationFilter: tự kiểm chứng lại với Identity
  → SecurityContext chứa ServiceActor bất biến
  → @PreAuthorize: quyền thao tác
  → application/domain service: chủ sở hữu, hub, trạng thái, dữ liệu hợp lệ
  → repository/query service: MySQL
  → DTO/ApiResponse: kết quả HTTP
```

`backend/security-core` là thư viện dùng chung, không có server/DB riêng. Thư viện tự cấu hình cho các service servlet. Gateway vẫn dùng WebFlux; Eureka là discovery nên không nhận filter nghiệp vụ này. Identity giữ filter và cookie-only refresh của đợt trước.

- `ServiceAuthenticationFilter` xử lý Bearer hoặc credential nội bộ; header `X-Auth-*` do phía gọi tự gửi không tạo ra danh tính. Sau request, SecurityContext được dọn và không lưu token trong principal.
- `ServiceActor` có username, email, customerId, authorities, hub/shipper và sessionId. Quyền được đọc từ kết quả introspection hiện tại, không lấy role cũ trong header. Identity kiểm chứng chữ ký, tài khoản, quyền và phiên.
- `ServicePermissions` tập trung biểu thức role, giữ alias cũ để tương thích. Controller mặc định ADMIN và khai báo quyền cụ thể cho từng handler. 267 handler / 268 route của 10 service có baseline quyền để chặn mở rộng quyền ngoài ý muốn.
- `@AuthenticationPrincipal` thay các tham số `X-Auth-*`; principal không dùng đến thì không đưa vào method. Controller nhận DTO, gọi service, bọc response. SQL/phân trang và điều phối dài đã chuyển khỏi controller.
- Application service chỉ được thêm khi có việc điều phối/quyền sở hữu/query cần tách. Không bọc thêm lớp cho một lời gọi đơn giản đã có service phù hợp. `@Transactional` giữ khóa và thao tác ghi/audit trong cùng transaction; query giữ read-only và isolation hiện có.
- Guard chủ sở hữu Customer/Driver, phạm vi hub, điều kiện chuyển trạng thái, idempotency và chữ ký provider vẫn nằm trong nghiệp vụ. Một số domain API hiện có nhận `username/scope` từ principal đã xác thực để giảm phạm vi thay đổi.

Container dùng `@NotNull`/`@Positive` cho trọng lượng bắt buộc và MapStruct `defaultValue = "false"` cho cờ reefer tùy chọn, để request thiếu/sai trả validation 400 và không đẩy NULL xuống cột MySQL bắt buộc. Các trường tùy chọn khác giữ cách map hiện có.

## Gọi giữa các service

`InternalRestClientFactory` chỉ gắn credential cho URL peer cấu hình sẵn. Feign Shipment có cấu hình riêng, không làm interceptor toàn cục. Tracking/routing, dispatch saga và device forwarder dùng credential đó. Client gọi PayOS, OSRM, TomTom hoặc nhà cung cấp email không mang credential nội bộ.

Principal nội bộ chỉ có `INTERNAL_SERVICE`, không có ADMIN. Chỉ RPC cần thiết được cấp quyền nội bộ; thông báo tự động và payment evidence inbox yêu cầu credential nội bộ, token ADMIN không thay thế được. Quy tắc dữ liệu/trạng thái của các RPC vẫn chạy.

Webhook payment và device ingress chỉ được miễn Bearer ở đúng service, route và phương thức POST; verifier chữ ký/khóa thiết bị của nghiệp vụ vẫn kiểm tra. Socket Chat giữ verifier riêng cho handshake; HTTP Chat chuyển principal đã kiểm chứng sang ChatActor. Gateway chuyển query token SSE hợp lệ thành Authorization trước khi chuyển tiếp; gọi trực tiếp service bằng query token không được chấp nhận.

## Mã lỗi và vận hành

Thiếu/sai/thu hồi token trả 401; thiếu quyền trả 403; Identity không truy cập được trả 503 và Retry-After. Malformed JSON/type mismatch trả 400. Không biến lỗi method security thành 500 bởi catch-all handler cũ.

Đợt này cố ý kiểm chứng phiên trực tiếp ở service, chưa thêm cache quyết định quyền. Cần tính cả hai lần introspection Gateway/service khi đo tải. Kết quả functional test không phải bằng chứng về throughput, HA, failover, độ chính xác CO₂ thực địa hoặc chấp thuận public domain.

## Kiểm tra và bàn giao

```bash
mvn -f backend/pom.xml verify
python scripts/verify-simple-carbon.py --business-guards
```

Lệnh thứ hai cần MySQL/Redis test và biến môi trường theo runner/CI; tạo schema và JVM fixture riêng. Không chạy trên schema nghiệp vụ thật. Bộ mở rộng kiểm tra gọi trực tiếp 10 service bằng header giả, query Customer, transaction cập nhật hồ sơ/note và audit retry relay.

Bước dựng graph dependency để quét bảo mật dùng `test-compile dependency:list -DskipTests`: fixture `security-core:tests` phải được gắn vào reactor trước khi Maven resolve cả dependency test. Chỉ chạy `compile dependency:list` sẽ thiếu classifier này; không cần cài library vào Maven repository chung. SBOM vẫn quét dependency compile/runtime/provided như trước; không bỏ qua bước quét hoặc hạ ngưỡng CVE.

Spotless check chạy ở `verify`, không tự sửa file trong CI. Khi chủ động format module đang sửa:

```bash
mvn -f backend/pom.xml -pl asset-service spotless:apply
```

Các ứng dụng bật `maven-jar-plugin.forceCreation` để Boot luôn đóng gói lại dependency dùng chung khi build incremental. Lượt nghiệm thu kiểm tra SHA-256 của `security-core` bên trong cả 10 JAR phải khớp thư viện vừa build; build thành công một mình chưa chứng minh JAR lồng bên trong đã mới. Identity chỉ bổ sung thiết lập build này trong đợt mở rộng.

Phần lớn diff ở các file Java không đổi nghiệp vụ là format/import thống nhất. Các kiểm thử cũ được giữ và chuyển theo ranh giới mới; test quyền thực sự chạy qua proxy/filter Spring Security. Baseline phải khớp toàn bộ URL và HTTP method thực tế của Spring, kể cả mảng alias như hai URL checklist trước chuyến. Kiểm tra annotation là kiểm tra metadata bổ sung, không thay thế nghiệm thu HTTP/MySQL.

## Kết quả nghiệm thu local

| Kiểm tra | Kết quả | Bằng chứng / giới hạn |
|---|---|---|
| Filter, introspection, method security, baseline 10 service và quyền truy vấn tài xế | 26/26 đạt | [Báo cáo](evidence/all-services-targeted-tests.json); baseline đối chiếu 267 handler, 268 URL/HTTP method với mapping thật của Spring. |
| MapStruct tạo container | 2/2 đạt | Mặc định không NULL và giữ giá trị khai báo rõ; không cộng các ca chạy lặp thành test mới. |
| Luồng Gateway/SQL, nghiệp vụ và các đường mới tách | **274/274 đạt** | [Báo cáo](evidence/all-services-business-native.json): 12 JVM, dữ liệu/tài khoản tổng hợp, MySQL/Redis riêng và OSRM replay; admission tắt. |
| Dependency đóng gói | 10/10 JAR khớp SHA thư viện mới | SHA và kết quả từng JAR trong báo cáo targeted. |

Các báo cáo gắn commit mã nghiệp vụ và hash toàn bộ backend/scripts/CI; working tree chỉ còn tài liệu lúc chạy native. Local có chạy các bộ SQL/Kafka/Chat/Hub hiện có và sửa các fixture không còn phù hợp với xác thực mới; một số test Asset tự skip theo tên schema an toàn. Kết quả full-suite chính thức lấy từ Checks của PR trên đúng commit bàn giao, không cộng test skip thành pass và không dùng số test của PR Identity cũ cho source mới.

Không đưa secret, token, log thô hay cấu hình private vào Git. Functional acceptance này không chứng minh tải production, độ chính xác CO₂ thực địa hoặc nghiệm thu domain.
