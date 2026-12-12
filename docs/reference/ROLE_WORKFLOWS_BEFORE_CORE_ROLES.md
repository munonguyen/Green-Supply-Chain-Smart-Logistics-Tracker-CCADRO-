> Tài liệu lịch sử trước khi thu gọn cấp quyền tài khoản trung tâm. Các số đo dưới đây thuộc bản cũ, không phải kết quả của thay đổi hiện tại. Xem [phạm vi hiện hành](../simplification/CORE_ROLES_VI.md).

# Vai trò và bàn giao nghiệp vụ của Verdant

Hệ thống có bốn nhóm vai trò nghiệp vụ. Khi cấp tài khoản, quản trị viên chọn nhóm rồi chọn phạm vi công việc. Ví dụ, điều phối viên và kiểm toán viên phát thải cùng thuộc Điều hành nhưng nhận hai bộ quyền khác nhau. Doanh nghiệp, bưu cục, mã giao hàng và chuyến được phân công xác định dữ liệu mà tài khoản được xử lý.

| Nhóm | Hồ sơ phân quyền | Quy trình và điểm bàn giao |
|---|---|---|
| Quản trị hệ thống | ADMIN | Lập đơn vị và doanh nghiệp → tạo nhân sự → chọn phạm vi → đối chiếu quyền → quản lý trạng thái và thu hồi phiên. Người quản trị cấp trưởng bưu cục. |
| Điều hành | DISPATCHER, OPERATOR trung tâm | Nhận vận đơn → kiểm tra tải, xe, tài xế và container → tính và chốt tuyến → phát lệnh → bàn giao cho tài xế → giám sát GPS và xử lý đề xuất đổi tuyến. OPERATOR trung tâm bao gồm nhiều nghiệp vụ hơn DISPATCHER. |
| Điều hành | SAFETY_MANAGER | Kiểm tra điều kiện an toàn, tình trạng phương tiện và bảo dưỡng → xử lý sự cố hoặc yêu cầu kiểm tra lại → trả kết quả cho điều phối. |
| Điều hành | ESG_AUDITOR | Đối chiếu chứng từ, nhiên liệu và quãng đường → tính phát thải sau chuyến → đối chuẩn và xuất báo cáo. Quyết định chọn hoặc đổi tuyến thuộc điều phối. |
| Điều hành | HUB_MANAGER | Nhận manifest tại bưu cục được gán → phân dải kiện → theo dõi giao hoặc hoàn → đối soát cuối ca. Có thể cấp nhân viên giao hàng và kiểm tra viên cùng bưu cục. |
| Điều hành | HUB_AUDITOR | Xem kiện, chứng từ POD, SLA và nhật ký trong bưu cục được gán. Đây là hồ sơ chỉ đọc. |
| Điều hành | SHIPPER | Kho đối tác 3PL tiếp nhận container về điểm đích → kiểm tra niêm phong → xác nhận bàn giao và đối chiếu chứng từ. Hồ sơ này giữ phạm vi của đối tác. |
| Tài xế và giao hàng | DRIVER đường dài | Nhận chuyến được giao → kiểm tra trước chuyến → xuất phát khi đủ điều kiện → gửi GPS hoặc báo sự cố → tới đích và bàn giao. |
| Tài xế và giao hàng | HUB_SHIPPER | Nhận kiện thuộc dải được giao → quét nhận tại bưu cục → giao và ghi POD hoặc xử lý giao thất bại → hoàn kiện, nộp COD và đóng ca khi đủ điều kiện. |
| Khách hàng | CUSTOMER | Tạo vận đơn cho doanh nghiệp → theo dõi giao hàng → xem chứng từ → xử lý hợp đồng, thanh toán và kết quả phát thải thuộc phạm vi doanh nghiệp. |

## Luồng qua các vai trò

```mermaid
flowchart TD
    A[Quản trị cấp tài khoản và phạm vi] --> C[Khách hàng tạo vận đơn]
    C --> O[Điều phối kiểm tra nguồn lực và chốt tuyến]
    O --> D[Tài xế kiểm tra trước chuyến]
    D -->|Đạt| T[Chạy chuyến và gửi GPS]
    D -->|Không đạt| S[An toàn xử lý và yêu cầu kiểm tra lại]
    S --> D
    T -->|Sự cố hoặc lệch tuyến| O2[Điều hành đánh giá và quyết định đổi tuyến]
    O2 --> T
    T --> B[Bàn giao tại điểm đích]
    B --> W[Kho đối tác ký nhận]
    B -->|Có chặng cuối| H[Bưu cục nhận manifest và giao dải kiện]
    H --> L[Nhân viên nhận kiện và giao]
    L -->|Giao được| P[Ghi POD và đối soát COD nếu có]
    L -->|Giao thất bại| R[Ghi lý do và xử lý giao lại hoặc hoàn]
    P --> E[Đối soát cuối ca]
    R --> E
    W --> F[Đối chiếu chứng từ và tính phát thải]
    E --> F
    F --> K[Khách hàng tra cứu và quyết toán]
```

## Quy tắc cấp quyền và mở rộng

- Danh mục tích hợp mới dùng `GET /api/v1/roles/business`. Mỗi nhóm chứa các hồ sơ và quyền của từng hồ sơ. `GET /api/v1/roles` tiếp tục phục vụ các ứng dụng đang đọc danh mục phẳng.
- Phản hồi đăng nhập và làm mới phiên trả về `businessRole` cho nhóm nghiệp vụ và `role` cho hồ sơ hiệu lực. Bộ kiểm tra quyền sử dụng hồ sơ hiệu lực và phạm vi dữ liệu.
- Mỗi lần cấp mới hoặc đổi phân quyền chọn một hồ sơ. Dữ liệu nhiều quyền đã tồn tại vẫn đọc được. Mã hồ sơ cũ tiếp tục xuất hiện trên chứng từ, tài khoản và nhật ký.
- Khi có phân công bưu cục, tài khoản DRIVER dùng phạm vi giao hàng. OPERATOR có bưu cục dùng phạm vi quản lý bưu cục, hoặc phạm vi giao hàng nếu được gán mã nhân viên giao hàng. Máy chủ xác định quyền hiệu lực khi đăng nhập, làm mới token và xác minh phiên.
- Thêm một bưu cục, doanh nghiệp hoặc xe bằng bản ghi và phân công. Chỉ bổ sung hồ sơ chuyên môn khi phát sinh một tập quyền nghiệp vụ khác. Dùng chức danh nhân sự cho chức danh tổ chức.
- Ở màn hình quản trị trung tâm, mục **Cấp tài khoản theo bưu cục** mở cổng bưu cục để gắn đơn vị và mã giao hàng. Hồ sơ kiểm tra POD được cấp tại đây.

## Phạm vi kiểm tra

`scripts/verify-role-test-accounts.py` chạy trên gateway QA cục bộ, kiểm tra đăng nhập, nhóm nghiệp vụ từ hồ sơ máy chủ, một API đại diện, chặn danh mục quản trị đối với tài khoản ngoài ADMIN và thu hồi phiên sau đăng xuất. Mỗi tài khoản thử phải có phân công tương ứng.

Các kiểm thử dịch vụ bao phủ điều kiện phát lệnh, chống phát lệnh trùng, kiểm tra xe trước chuyến, chuyến của tài xế khác, POD, carbon, hợp đồng và thanh toán. Bộ kiểm thử bưu cục kiểm tra phân kiện, bằng chứng ảnh, giao thất bại, hoàn hàng, COD và điều kiện đóng ca. Đây là các kịch bản riêng với dữ liệu kiểm thử. Khả năng chịu tải và độ trễ khi tăng số xe, người dùng hoặc bưu cục cần đo riêng.

### Kết quả đối chiếu trên QA

| Tình huống | Kết quả quan sát |
|---|---|
| Danh mục IAM | 4 nhóm, 11 hồ sơ. Biểu mẫu quản trị hiển thị 4 lựa chọn chính. Chọn phạm vi chuyên môn mới quyết định bộ quyền. |
| Đăng nhập trên Chromium | 11/11 hồ sơ mở đúng cổng điều hành, khoang lái, bưu cục hoặc khách hàng. |
| Phiên qua gateway | 11/11 hồ sơ xác nhận đúng nhóm, đọc API nghiệp vụ đại diện và đăng xuất thành công. Tài khoản ngoài ADMIN bị từ chối đọc danh mục quyền quản trị. |
| Cấp tài khoản tại bưu cục | Trưởng bưu cục cấp kiểm tra viên tại bưu cục của mình. Đã xác nhận quyền đọc nhật ký, thu hồi phiên khi khóa, đăng nhập sau mở khóa, xóa mềm và khôi phục. Tài khoản QA được xóa mềm sau bài thử. |
| GPS container | OPERATOR trung tâm đọc được trạng thái gắn thiết bị với container qua gateway và Asset Service. |
| Bưu cục có nhiều màn hình trực tiếp | Với pool 4 kết nối PostgreSQL, 8 luồng SSE mở đồng thời và 12/12 lượt đọc workspace thành công, tối đa 453 ms ở lượt đo. Subscription SSE không mở giao dịch cơ sở dữ liệu. |
| Kiểm thử tự động | 221 kiểm thử frontend. 226 kiểm thử backend qua các lượt chạy, bao gồm 7 bài tích hợp chat được bật và chạy riêng với MongoDB. |

Số đo trên thuộc một môi trường QA. Các bài kiểm tra trạng thái nghiệp vụ dùng nhiều bộ dữ liệu riêng. Việc chạy một vận đơn xuyên suốt với tài xế, kho đối tác, nhà cung cấp thanh toán thật và tải giờ cao điểm vẫn cần nghiệm thu hiện trường.
