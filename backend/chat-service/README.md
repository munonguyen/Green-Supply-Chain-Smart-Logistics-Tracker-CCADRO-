# Chat Service — MySQL

REST `8090`, Socket.IO `8091`, qua Gateway `/api/v1/chat/**`. Giữ service độc lập và API hiện có; danh tính được kiểm tra lại với Identity. Không cần MongoDB để chạy phiên bản này.

- Migration: `backend/db/mysql/V009__chat_mysql.sql`, chạy trước JAR mới.
- Bảng: `chat_conversation`, `chat_member`, `chat_message`, `chat_message_read`, `chat_reaction`, `chat_preference`, `chat_socket_session`.
- Cấu hình: `DB_HOST`, `DB_PORT`, `DB_NAME`, `DB_USER`, `DB_PASSWORD`, giống các service khác. Dùng `JdbcTemplate` và câu SQL có tham số trong `repository/`; entity là POJO, không tự tạo bảng.
- Tạo phòng và thành viên là một transaction. Tin nhắn và read-state ban đầu là một transaction. Repository trả về sau commit, sau đó service mới phát `ChatChangedEvent`.
- ID DM và ID tin gửi lại vẫn có tính xác định; unique primary key chống trùng. Trùng cùng nội dung trả kết quả cũ; trùng khác nội dung 409. Thành viên nhóm dùng cập nhật `version` có điều kiện; stale writer nhận 409.
- Thứ tự tin dùng `created_at` UTC chính xác microsecond rồi `id`. Cursor trả từ giá trị đúng độ chính xác đã lưu; không dùng thời gian nanosecond chưa lưu trong DB.
- API vẫn kiểm tra membership, owner mời thành viên và phạm vi pin/mute. Lỗi DB trả 503, không báo tin đã được xác nhận. Socket ticket vẫn cần đăng nhập, một lần sử dụng và kiểm tra Origin.

Kiểm tra bằng MySQL riêng đã áp dụng V009, không dùng schema nghiệp vụ vì test dọn các bảng Chat:

```bash
CHAT_TEST_MYSQL_URL='jdbc:mysql://127.0.0.1:3306/chat_test?connectionTimeZone=UTC&useAffectedRows=true' \
CHAT_TEST_MYSQL_USER=chat_test CHAT_TEST_MYSQL_PASSWORD="$CHAT_TEST_PASSWORD" \
  mvn -f backend/pom.xml -pl chat-service -am verify
```

Unit tests luôn chạy; integration chạy khi có `CHAT_TEST_MYSQL_URL`. Xem [chuyển lịch sử Mongo sang MySQL, đối chiếu và rollback](../../docs/simplification/MYSQL_ONLY_VI.md).
