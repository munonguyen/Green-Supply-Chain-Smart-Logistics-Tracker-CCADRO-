# Clean code và ranh giới dùng Mono

Hệ thống giữ Spring MVC/JPA/MySQL cho nghiệp vụ. Gateway dùng WebFlux. API tổng hợp runtime health của Identity là một luồng đọc HTTP bất đồng bộ được bổ sung `Mono`; response JSON và quyền ADMIN được giữ nguyên.

## Phân lớp và kiểu dữ liệu

- Controller nhận/validate đầu vào, gọi service và bọc response. Với `Mono`, `service.health().map(ApiResponse::success)` chỉ thực hiện việc bọc response.
- Service quyết định quyền sở hữu, phạm vi driver/customer/hub, trạng thái và transaction.
- Repository nhận tham số có tên và kiểu rõ ràng. Các bộ lọc liên quan dùng record `UserListCriteria`, `StaffListCriteria`, `TripSearchCriteria`; tên thuộc tính JPA và việc tạo map predicate nằm trong repository.
- Danh sách shipment `null` nghĩa là không có bộ lọc batch; danh sách rỗng không được đổi thành truy vấn tất cả. Một shipment cụ thể tiếp tục có ưu tiên hơn batch. Service vẫn kiểm tra giới hạn 100 phần tử và ép driver scope trước khi tạo criteria.
- `TripService` và `MessageService` có một constructor đầy đủ qua `@RequiredArgsConstructor`. Fixture kiểm thử truyền đủ dependency; production code không chứa constructor chỉ dành cho test với dependency `null`.
- Các constraint dùng lại thuộc `validation`; phép chuyển đổi thuần thuộc `utils`. Không gom quyết định nghiệp vụ vào một lớp tiện ích tổng hợp.

## Chỗ dùng Mono

| Luồng | Cách thực hiện |
|---|---|
| Gateway xác thực Identity, Redis quota, proxy | Giữ pipeline Reactor hiện có, có timeout và circuit breaker phù hợp |
| Identity `/api/v1/admin/system/health` | `Mono` trả về MVC async; các probe HTTP dùng WebClient |
| Eureka `DiscoveryClient` | API blocking được bọc bằng `fromCallable` và scheduler riêng có giới hạn |
| CRUD, ghi ledger/outbox, điều phối có khóa SQL | Giữ service và transaction đồng bộ với JPA/JDBC |

`SystemHealthService.health()` là publisher cold: discovery/probe bắt đầu khi có subscriber. Các service được probe đồng thời, nhưng kết quả giữ thứ tự cố định. Mỗi service có deadline 3 giây; quá hạn vẫn có một dòng `CHECK_TIMEOUT`, không làm mất dòng hoặc làm hỏng toàn bộ báo cáo. Lỗi discovery tạo `CHECK_FAILED`; kết quả probe HTTP không thành công tiếp tục được phản ánh trong trạng thái hiện hành.

WebClient không tạo thread/pool mới cho mỗi request:

- Pool dùng chung tối đa 24 kết nối, tối đa 48 lượt chờ, thời gian chờ pool 300 ms.
- Connect timeout 700 ms, response timeout 1.200 ms, giới hạn body 64 KiB, không theo redirect.
- Mỗi service probe tối đa hai instance đồng thời. Các kết nối và scheduler có lifecycle do Spring quản lý.
- Scheduler discovery có tối đa bốn backing thread và hàng đợi giới hạn theo cấu hình Reactor. Chỉ lời gọi discovery blocking chạy trên scheduler này.
- Khi publisher bị hủy/timeout, cancellation truyền xuống HTTP subscription. Deadline vẫn cần thiết vì không thể giả định mọi thư viện blocking đều dừng ngay khi nhận interrupt.

Chỉ chấp nhận URI HTTP/HTTPS có host và không có user-info. Gateway được kiểm tra qua route public read-only vì Gateway chủ động ẩn Actuator. Payload upstream không được đưa vào báo cáo trả cho người dùng.

## Authentication khi MVC trả response bất đồng bộ

`@PreAuthorize` vẫn kiểm tra trước khi chạy controller. Authentication filter lưu context đã xác thực vào `RequestAttributeSecurityContextRepository`; Spring Security khôi phục context đó khi MVC async dispatch hoàn thành. Context chỉ tồn tại trong request, không tạo HTTP session và không tin các header `X-Auth-*` từ client.

Các callback probe không đọc `SecurityContextHolder`. Nếu một luồng reactive khác cần identity, truyền principal đã xác thực theo tham số thay vì dựa vào ThreadLocal của thread ban đầu.

Không mở quyền toàn bộ dispatcher ASYNC để né lỗi 401/403. Các test kiểm tra admin nhận đúng envelope sau async dispatch, customer bị từ chối, header giả không xác thực được, và không sinh session.

## Quy tắc cần giữ khi viết thêm code

1. Trả publisher cho framework quản lý subscription. Không tự `subscribe()` hoặc gọi `block()` trong luồng request reactive.
2. `Mono.just(repository.findAll())` thực thi truy vấn trước khi subscribe và vẫn blocking. JPA/JDBC không tự trở thành reactive khi đổi kiểu trả về.
3. Không đưa transaction JPA có khóa hàng sang một lambda Reactor chạy trên thread khác. Cần thiết kế ranh giới transaction riêng nếu thay cả persistence stack; đợt này không thực hiện thay đổi đó.
4. Chỉ chuyển lỗi thành trạng thái thay thế ở đúng nghiệp vụ đọc health. Lỗi thanh toán, dữ liệu và phân quyền vẫn đi qua cơ chế lỗi của chúng.
5. Không cache kết quả xác thực để đổi lấy tốc độ khi điều đó làm chậm việc thu hồi phiên.

AST checks bảo vệ controller mỏng, cấm query builder ở service và bắt một số lỗi Reactor rõ ràng như `block()`, tự `subscribe()` hoặc persistence call trực tiếp trong `Mono.just`. Đây là guard hỗ trợ review, không phải chứng minh mọi lời gọi bên trong publisher đều non-blocking.

Kiểm thử bổ sung dùng StepVerifier/virtual time cho tính lazy, deadline và cancellation; HTTP server thật cho WebClient; MockMvc async dispatch cho authentication; và fixture HTTP/MySQL cho luồng admin qua Gateway lẫn gọi thẳng Identity.
