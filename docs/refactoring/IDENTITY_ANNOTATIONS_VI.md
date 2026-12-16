# Clean Identity Service theo cấu trúc và annotation của BookShop

Tham khảo [BookShop tại commit 536bb6b](https://github.com/munonguyen/BookShop/tree/536bb6b12b0348d1db2315795541a22ba38a074d/identity-service). Phạm vi thay đổi là **Identity Service**, cùng workflow kiểm tra liên quan; giữ API hiện tại, microservices, MySQL và năm role nghiệp vụ. Đây không phải xác nhận rằng toàn bộ hệ thống đã hoàn chỉnh để public.

## Cấu trúc sau thay đổi

```text
HTTP request / Bearer token
  → SecurityFilterChain (stateless, public endpoints rõ ràng)
  → IdentityAuthenticationFilter
      → AuthenticationService.introspect: chữ ký, hạn token, tài khoản và session hiện tại
      → IdentityPrincipal / SecurityContext (không lưu access token vào credentials)
  → @PreAuthorize tại controller / các entry point service phù hợp
  → @AuthenticationPrincipal cung cấp người gọi đã xác thực
  → service: quy tắc nghiệp vụ, phạm vi dữ liệu, transaction
  → repository / query service: MySQL
  → controller bọc kết quả và mã HTTP
```

`IdentityAuthenticationFilter` chỉ thực hiện xác thực. Các điều kiện role theo URL trong filter và `CallerAuthUtils` đã được bỏ. Controller không đọc `X-Auth-Username`, `X-Auth-Scope` hoặc `X-Auth-Hub-Code` làm credential nữa. Dùng một lần introspection tại ranh giới Identity; các endpoint session/profile được lấy người gọi từ context, tránh introspect lại trong controller.

Các endpoint công khai vẫn gồm đăng nhập, đăng ký CUSTOMER, refresh, introspection, logout, careers và health như trước. Tập POST auth được chia sẻ giữa filter và security chain. Refresh tiếp tục nhận credential qua cookie HttpOnly, không lấy refresh token trong JSON. Form login, HTTP Basic, session HTTP và tài khoản mặc định do Boot sinh được tắt; Identity xác thực bằng cơ chế JWT/session của dự án.

BookShop có cấu trúc SecurityConfig hữu ích, nhưng `CustomJwtDecoder` ở commit tham khảo chỉ dùng `SignedJWT.parse`. Verdant tiếp tục dùng verifier hiện tại để xác minh token và trạng thái thu hồi; không thay bằng parser đó.

## Dùng annotation vào đúng trách nhiệm

| Annotation | Cách áp dụng |
|---|---|
| `@Configuration`, `@Bean`, `@EnableWebSecurity`, `@EnableMethodSecurity` | Khai báo một security chain; filter chỉ được đăng ký trong chain, tắt đăng ký servlet tự động để tránh chạy hai lần. |
| `@PreAuthorize` | Quyền mặc định ở cấp lớp; method có nhu cầu khác ghi đè rõ ràng. Các policy lặp dùng hằng `IdentityAccess`, gồm alias role cũ để giữ tương thích. |
| `@AuthenticationPrincipal` | Inject `IdentityPrincipal` bất biến chứa username, authority, hub/shipper và session ID đã được xác minh. Không chuyển credential từ header thành tham số nghiệp vụ. |
| `@RequiredArgsConstructor`, `@FieldDefaults(makeFinal = true)` | Constructor injection cho các dependency bắt buộc. AuthenticationService/UserService dùng một constructor sinh bởi Lombok; dependency thu hồi session của User/Hub Service trở thành bắt buộc. Không thể âm thầm bỏ thu hồi phiên do field chưa được inject. |
| `@Service`, `@Transactional` | Điều phối nghiệp vụ và transaction trong service. Query/read model dùng read-only; dashboard/list giữ isolation đọc nhất quán. Browser-session coordinator không mở transaction bao quanh nhiều thao tác cấp/thu hồi phiên độc lập. |
| `@Mapper(componentModel = "spring")`, `@BeanMapping(ignoreByDefault = true)`, `@Mapping` | MapStruct tạo bản cập nhật hồ sơ cá nhân chỉ với firstName, lastName, email, phoneNumber. Các field role, company, hub, trạng thái, KYC và ghi chú không được map dù có trong payload. |
| `@Valid`, `@NotBlank`, `@Pattern` | Kiểm tra request tại HTTP boundary. Trạng thái tài khoản hub dùng DTO thay cho `Map`, chỉ nhận ACTIVE/LOCKED; thiếu hoặc sai trạng thái trả 400. |
| `@RestControllerAdvice`, `@ExceptionHandler` | Lỗi nghiệp vụ giữ response API hiện có; AccessDenied trả 403, JSON sai/kiểu tham số sai trả 400, không rơi vào lỗi 500 chung. |
| `@ToString.Exclude` | Loại mật khẩu và mật khẩu tạm khỏi `toString` do Lombok sinh ở các request có credential. Không đưa `@Data` lên service/entity chỉ để giảm số dòng. |
| `@PreDestroy` | Giữ việc đóng executor probe của service giám sát khi ứng dụng dừng. Constructor có khởi tạo HTTP client được giữ rõ ràng thay vì cố thay bằng Lombok. |

Ví dụ ranh giới HTTP gọn:

```java
@PutMapping("/me")
@PreAuthorize(IdentityAccess.AUTHENTICATED)
public ApiResponse<UserResponse> updateOwnProfile(
        @Valid @RequestBody UserUpdateRequest input,
        @AuthenticationPrincipal IdentityPrincipal caller) {
    return ApiResponse.success(userService.updateOwnProfile(caller.username(), input));
}
```

## Phân quyền không thay thế điều kiện nghiệp vụ

- Đọc hồ sơ theo UUID cần ADMIN hoặc kiểm tra ownership trước khi truy xuất dữ liệu cá nhân. Đọc theo username phải là chính người gọi hoặc ADMIN.
- Danh bạ của OPERATOR vẫn chỉ có DTO tối thiểu, không có giấy tờ, thông tin liên hệ riêng và ghi chú HR; không được đọc tài khoản đã xóa.
- Hồ sơ doanh nghiệp có policy đọc/gửi riêng: ADMIN hoặc CUSTOMER được gửi; OPERATOR và alias tương ứng chỉ đọc trạng thái của chính mình; DRIVER/REVIEWER không vào luồng này. Có ma trận kiểm tra cho bảy role/alias.
- Reviewer có thể xử lý và duyệt tuyển dụng. Alias SAFETY_MANAGER chỉ có quyền xem/xử lý như trước, không tự có quyền approve nếu thiếu vai trò approver.
- Quyền truy cập hub và phạm vi hub là hai điều kiện riêng. `HubScopePolicy` chặn truy cập hub khác/ALL và tài khoản chưa được gán hub. Quy tắc không cho manager tự cấp manager vẫn ở service.
- Trạng thái, chữ ký hồ sơ, tính duy nhất và các ràng buộc SQL hiện tại tiếp tục được giữ. Annotation không thay thế các guard này.

## Controller và service đã tách lại

- `AuthController` không truy cập UserRepository hoặc tự dựng danh bạ; dùng `ChatDirectoryService`. Điều phối cookie/session tách thành `RefreshTokenCookie` và `BrowserSessionService`.
- `UserController` chỉ nhận request/người gọi và bọc kết quả. Lọc danh bạ và whitelist cập nhật hồ sơ nằm ở service/mapper.
- `PagedListController` không giữ EntityManager/JdbcTemplate hoặc SQL. `IdentityListQueryService` giữ read model phân trang hiện có; không đổi thuật toán SQL để tuyên bố đã tối ưu tải.
- Dashboard, kiểm kê dữ liệu, probe service và health DB có service riêng. Các read service trả dữ liệu; envelope/mã HTTP do controller tạo.
- Service hub nhận `IdentityPrincipal` thay cho bộ ba username/scope/hub lấy từ header. Các entry point được bảo vệ bằng method security; service vẫn kiểm tra phạm vi bản ghi và ghi audit.

Read model vẫn đọc schema MySQL chung theo kiến trúc MVP hiện có. Chưa tách database theo service hoặc thêm Elasticsearch, sharding, replica trong đợt clean code này.

## Format và kiểm chứng

Theo công cụ trong BookShop, Identity dùng Spotless 2.43.0 + Palantir Java Format 2.39.0, sắp xếp import, bỏ import thừa và kiểm tra whitespace. Phạm vi áp dụng là controller, service, security, main/config/mapper/exception được sửa và các test Identity. Không chạy formatter vào mọi module chỉ để tạo diff lớn.

```bash
# Áp dụng format khi phát triển
mvn -f backend/identity-service/pom.xml spotless:apply

# Compile + test + package + kiểm tra format, gồm các module phụ thuộc
mvn -f backend/pom.xml -pl identity-service -am verify
```

`verify` chỉ check format; build CI không tự sửa source. Các workflow core và image acceptance được bật cho nhánh/PR refactor này.

Kiểm tra phân quyền dùng MockMvc với **SecurityFilterChain và controller proxy thật**, không dùng lời gọi `new Controller()` để chứng minh `@PreAuthorize` có hiệu lực. Có ca giả mạo header, role gần giống, quyền sở hữu, thu hồi role/session, Reviewer/Customer/Driver, cookie-only refresh, malformed JSON và status DTO. Unit test mapper xác nhận không thể tự nâng quyền qua hồ sơ cá nhân; test hub kiểm tra cả method-security proxy và phạm vi dữ liệu. Một contract test nhắc thiếu authorization annotation trên private handler.

Kết quả nghiệm thu và phạm vi dữ liệu tổng hợp được lưu riêng ở thư mục `evidence`; không đưa secret, cookie, log thô hoặc file cấu hình private vào Git.

## Kết quả nghiệm thu mã nghiệp vụ

Bộ native đầu tiên xác nhận mã nghiệp vụ `343af3cf23e8bfd88daf5bfe658b4dcf8c9defd3`. Lượt local cuối bổ sung matrix hồ sơ doanh nghiệp và thống nhất mã lỗi; snapshot Java/pom được lưu trong bằng chứng, CI kiểm tra lại trên commit PR.

| Kiểm tra | Kết quả | Giới hạn |
|---|---|---|
| Identity module `verify` | **88 test, 0 fail/error/skip**, package và Spotless check đạt | [Bằng chứng snapshot cuối](evidence/identity-module-verification.json). Các module phụ thuộc local có 8 test hạ tầng opt-in bị skip; không tính chúng thành pass. |
| Toàn quy trình qua Gateway/SQL | **232/232 đạt** | [Bằng chứng](evidence/identity-business-native.json). 12 JVM, schema MySQL và tài khoản tổng hợp riêng, OSRM replay. Admission tắt trong lượt này; không chứng minh capacity hoặc độ chính xác CO₂ thực địa. |

Bộ native dùng JAR Identity mới và các JAR service khác hiện có; JVM test đã dừng. Không thay thế ứng dụng preview đang chạy hoặc ghi vào schema nghiệp vụ thật. Báo cáo CI toàn bộ source/image được bổ sung sau khi workflow trên nhánh kết thúc; không gắn kết quả CI của bản cũ cho mã mới.
