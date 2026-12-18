# Controller mỏng theo BookShop

Tham chiếu các `UserController`, `AuthenticationController`, `PostController` và `ConversationController` của BookShop: controller bind input, gọi service và bọc response. Dùng `@RequiredArgsConstructor`, `@FieldDefaults`, DTO, `@Valid` và annotation phân quyền hiện có.

Ví dụ thực tế sau sửa:

```java
@GetMapping("/trips/{tripId}")
@PreAuthorize(ServicePermissions.TRACKING_READ)
public ApiResponse<Trip> getTrip(
        @PathVariable UUID tripId,
        @AuthenticationPrincipal ServiceActor caller) {
    return ApiResponse.success(application.getTrip(tripId, caller));
}
```

`TrackingApplicationService` kiểm tra tài xế có sở hữu chuyến trước khi gọi domain service. Controller không chọn driver, không tự lọc dữ liệu, không gán người duyệt và không gọi mapper/repository. `ApiResponse.success` là factory hiện có tương đương thao tác builder bọc result, giữ nguyên schema response của từng service.

- Tracking chuyển kiểm tra chủ chuyến, bộ lọc tài xế, mapping telemetry/alert và kết quả tính lại tuyến về application service. Nội dung thông báo và payload khi không có đề xuất được giữ nguyên.
- Incident, Carbon, Payment chuyển kiểm tra phạm vi dữ liệu, binding actor/người duyệt và điều phối về application service; các guard trạng thái và transaction domain vẫn chạy.
- Hub và Hub IAM chuyển mapping principal/context và DTO response khỏi controller. Các application service dùng constructor injection và method security; không tạo thêm microservice hoặc role.
- Routing dùng default query parameter của Spring và mapping response trong service. Cursor Chat dùng `@Size`; decoder vẫn kiểm tra dữ liệu ở tầng service. Lỗi validation parameter trả đúng HTTP status thay vì thành 500.
- Health dùng response DTO định kiểu; HTTP 200/503, trường JSON và việc không lộ chi tiết kết nối vẫn được giữ.

Các thao tác HTTP như nhận cookie/header, ghi hoặc xóa cookie, bọc `ApiResponse`, trả SSE và HTTP status vẫn thuộc HTTP layer. Không chuyển cookie refresh sang body hoặc sao chép decoder chỉ parse JWT của dự án tham chiếu.

## Kiểm tra ranh giới

```bash
JAVA_HOME=/path/to/jdk17 python3 -m unittest discover -s scripts/tests -p test_controller_boundaries.py -v
```

Bộ kiểm tra dùng parser AST của JDK 17 cho toàn bộ REST controller của 11 service, không dùng regex đếm từ `if` nên không báo nhầm comment/string. Nó chặn nhánh điều kiện, vòng lặp, try/catch, business guard, sửa actor và stream mapping trong controller; chặn dependency mapper/repository/JDBC. Các fixture của checker kiểm tra cả trường hợp hợp lệ và vi phạm. Bộ này chạy cùng tests của development setup trong CI.

Các test hồi quy kiểm tra bằng Spring MVC/Security hoặc service thật với collaborator được mock: quyền chủ chuyến trước khi đọc dữ liệu, không cho chọn driver khác/đọc bản xóa mềm, actor ghi nhận lấy từ principal, trọng số mặc định/khai báo, JSON health và validation cursor. Full-suite/HTTP-MySQL và image acceptance được kiểm tra trong Checks của PR; không dùng số test cũ làm kết quả cho commit mới.

Xem thêm [ranh giới repository, validation và utils](REPOSITORY_VALIDATION_UTILS_VI.md) cho phần dưới application service.
