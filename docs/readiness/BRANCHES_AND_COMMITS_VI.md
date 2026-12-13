# Nhánh và cách chia commit

## Nguồn hiện hành

| Nhánh | Vai trò / hành động |
|---|---|
| `fix/business-workflows-and-flow-docs` / PR #7 | Kế thừa #6: sửa giao dịch hub/COD/POD/ca, UI live và bộ ảnh [flow nghiệp vụ](../flows/README.md). |
| `chore/project-readiness-and-setup` | Đợt tổng quan hiện tại: setup an toàn, smoke trung thực, audit và lộ trình. PR mới dựa trên PR #5. |
| `simplify/core-roles-keep-services` / PR #5 | Nguồn ứng dụng hiện hành: các service chính, 4 role, MySQL kể cả Chat, chu kỳ chuyến và ước tính CO₂ TTW. |
| `fix/gateway-production-hardening` / PR #2 | Nền Gateway/platform của #5. Review nền này trước #5. |
| `fix/carbon-measurement-ledger` / PR #3 | Phương án ledger lớn cũ; V008 khác, không ghép vào V008 đơn giản. |
| `simplify/intern-logistics-mvp` / PR #4 | Phương án 3 service cũ, không dùng thay cho yêu cầu giữ các service chính. |
| `main`, `develop`, `initial/*`, `complete/*`, `feature/*` | Snapshot/lịch sử trước sửa hiện hành; không đồng bộ tất cả nhánh về cùng head vì sẽ mất ý nghĩa phân loại. |
| `codex/history-jun-dec-2026`, `backup/integrate-before-redate-20261210` | Lịch sử tái lập ngày và bản sao lịch sử gốc; giữ để truy vết, không trộn vào lộ trình tháng 6 mới. |

Có nhánh không chung tổ tiên do lần tái lập lịch sử trước đây. `main` cũ và head hiện hành không có merge-base; không tự force-push `main`, không dùng merge `ours` hay `--allow-unrelated-histories` để giả vờ đã tích hợp. Việc chọn default branch/phát hành cần quyết định riêng sau review. Tài liệu này không thay đổi nhánh mặc định.

Thứ tự review: **PR #2 → PR #5 → PR #6 → PR #7**. Các PR đang xếp chồng; merge/retarget theo thứ tự, chạy lại CI khi base thay đổi. Không ghép PR #3/#4 chỉ để “đủ nhánh”.

## Ba nhóm commit cho đợt này

1. **Setup và quản lý process:** môi trường riêng, gói JAR/frontend/venv, PID ownership, port conflict/readiness, dừng đúng project. Đây là một nhóm chạy được cùng nhau.
2. **Kiểm tra có kết quả thật:** smoke chỉ đọc, simulator phân biệt dry run/live failure, kiểm tra hồi quy công cụ và runner cài sạch trên CI.
3. **Tổng quan và lộ trình:** README, ma trận mức hoàn thiện, roadmap tháng 6–12, bản đồ nhánh/SHA.

Đây là chia theo mục đích, không cân ngày/đếm dòng cho đẹp. Lỗi phát hiện từ CI có thể cần commit sửa thêm; không sửa ngày, tác giả hoặc tạo commit rỗng để giữ số lượng định trước. Không viết lại các commit đã push của PR #2/#5.

## Đối chiếu nhánh

`branches.json` là snapshot các ref đã fetch ở thời điểm audit, có SHA, phân loại và quan hệ ancestry. Nó không phải chứng nhận mọi nhánh đã chạy hoặc có quyền merge. Nhánh readiness mới có thể chưa có trong snapshot trước lần push đầu; chạy lại khi cần:

```bash
git fetch origin
python3 scripts/audit-branches.py --output /tmp/verdant-branches-current.json
```

`verify-branch-integration.py` là công cụ kiểm tra manifest tích hợp **lịch sử** của một mốc khác; không dùng kết quả ancestry thất bại trên lịch sử đã tái lập ngày để tự merge/cherry-pick lại toàn bộ nhánh. Tính năng cần đối chiếu bằng code/API và kiểm thử.

Nhánh hiện tại giữ các module đã có; không xoá remote branch, không đẩy cùng nội dung vào hàng chục nhánh feature cũ. Lịch sử thay đổi thật và khác biệt của từng phương án được bảo toàn.
