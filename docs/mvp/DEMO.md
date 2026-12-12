# Demo một chu kỳ trong 5–10 phút

Chuẩn bị một DB demo mới và `APP_DEMO_ENABLED=true`. Dùng ba cửa sổ trình duyệt/profiles khác nhau để giữ phiên độc lập.

1. **Khách `customer`:** tạo đơn từ “Cảng A” đến “Kho B”, 5 tấn.
2. **Điều phối `operator`:** mở đơn, gán xe `51C-DEMO` 12 tấn và tài xế `driver`.
3. **Tài xế `driver`:** chỉ thấy chuyến được giao; bấm bắt đầu.
4. Ghi tên người nhận và xác nhận giao hàng. Giải thích tại sao xe chưa được điều phối sang chuyến khác.
5. Sau đoạn quay về, hoàn tất với tổng 120 km, trong đó 20 km rỗng.
6. Khai tồn đầu 200 L, nạp 50 L, tồn cuối 140 L, tháo 10 L. Tiêu thụ là **100 L**, không phải 50 L đã mua. Xác nhận số liệu phủ toàn chu kỳ, kèm căn cứ.
7. **Điều phối:** đối chiếu rồi duyệt. CO₂ TTW tham khảo khoảng **269,720 kg**, không cộng thêm phát thải 20 km rỗng.
8. **Khách:** thấy kết quả của đơn mình; không xem tồn bồn hoặc đơn khách khác.
9. Tải CSV. Thử nộp bản điều chỉnh và giải thích vì sao số cũ tạm rời báo cáo cho đến khi bản mới được duyệt.

## Những điều cần tự giải thích được

- Ba vai trò được kiểm tra ở đâu? Vì sao chỉ ẩn nút trên frontend là chưa đủ?
- Ba service sở hữu dữ liệu nào? Vì sao không dùng JOIN/khóa ngoại xuyên service?
- Controller, service, repository và entity làm nhiệm vụ gì?
- Vì sao `DELIVERED` khác `COMPLETED`?
- Vì sao không gán được một xe/tài xế cho hai đơn đang mở, kể cả hai yêu cầu đồng thời?
- Vì sao lượng dầu mua khác lượng tiêu thụ?
- Hệ số đến từ đâu? Phạm vi TTW CO₂ khác CO₂e WTW thế nào?
- Khi dữ liệu chưa duyệt hoặc bị điều chỉnh, vì sao không hiển thị 0 hoặc cộng cả hai bản?
- Cookie phiên/CSRF ở Gateway khác JWT nội bộ như thế nào? Vì sao không lưu mật khẩu/token vào localStorage?
- Khi Carbon dừng, phần điều phối còn hoạt động thế nào? Timeout và 503 có ý nghĩa gì?

Nên chạy từng luồng, đọc file tương ứng rồi tự sửa một yêu cầu nhỏ, chẳng hạn thêm ghi chú giao hàng hoặc bộ lọc trạng thái. Mô tả đúng phần tự làm, phần tham khảo và phần dùng công cụ hỗ trợ theo quy định nơi học/làm.

## Kiểm tra bằng HTTP

Trong **demo cục bộ**, script sau tạo tài khoản/đơn/xe có nhãn Synthetic qua API thật:

```bash
MVP_SMOKE_PASSWORD='giá trị APP_INITIAL_PASSWORD của demo' python3 scripts/smoke.py
```

Chỉ chạy trên DB thử/demo. Script kiểm tra trang React đóng gói, đăng nhập/CSRF, giao hàng tách kết thúc chu kỳ, cân bằng bồn, duyệt khác vai trò và báo cáo không cộng trùng. Nó không kiểm chứng mức chính xác ngoài thực địa.
