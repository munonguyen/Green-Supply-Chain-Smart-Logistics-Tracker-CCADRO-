# Tái lập ngày commit từ tháng 6 đến tháng 12/2026

Thực hiện ngày 10/12/2026 theo yêu cầu viết lại ngày/lịch sử commit. **Đây là các mốc ngày được phân bổ lại, không phải bằng chứng công việc thực tế đã được làm vào những ngày đó.**

## Phạm vi

150 commit là tổ tiên của `d91af1ef4ec4e0ba6e37483658b07100c4f18370` trên nhánh `codex/integrate-all-branches` được tái lập ngày tác giả và ngày ghi commit. Giữ nguyên tác giả, người ghi commit, thông điệp, toàn bộ cây nội dung của từng commit, thứ tự cha và 21 commit merge.

Khoảng mới: **2026-06-01T09:00:00+07:00 → 2026-12-10T16:40:00+07:00**, UTC+07. Lấy thứ tự `git rev-list --reverse --date-order` để bảo toàn quan hệ cha–con và trình tự lịch sử cũ. Phân bổ đều qua các khung giờ ngày trong tuần; không tạo thêm commit rỗng để lấp tháng.

Lịch sử gốc có mốc 22/10–10/12/2026, được giữ ở [nhánh backup](https://github.com/munonguyen/Green-Supply-Chain-Smart-Logistics-Tracker-CCADRO-/tree/backup/integrate-before-redate-20261210). Bảng [cũ → mới](commit-map-20261210.csv) giữ cả hai loại ngày gốc và ngày được tái lập. [Báo cáo máy đọc được](report-20261210.json) lưu hash đầu nhánh và kết quả kiểm tra.

## Kiểm tra nội dung

- Đã đọc lại toàn bộ 150 commit mới và so sánh tree, thông điệp, danh tính và các header không đổi với commit cũ.
- Mọi quan hệ cha được ánh xạ đúng thứ tự, không làm phẳng merge.
- Tree ở đầu nhánh trước/sau: `617ea275958b1b10ec5cabd0aa6c041bf7cfa396` — giống hoàn toàn.
- Các commit được gán thời gian tăng dần; commit cha luôn có thời điểm sớm hơn commit con; không có thời điểm tương lai.
- Commit ghi nhận thao tác tái lập này chỉ cập nhật tài liệu/đối chiếu và có ngày thực hiện hiện tại. Commit đó nằm ngoài 150 commit được phân bổ lại.

## Truy vết và khôi phục

Backup remote: `backup/integrate-before-redate-20261210`, đầu nhánh `d91af1ef4ec4e0ba6e37483658b07100c4f18370`.

Git bundle đã được kiểm tra bằng `git bundle verify`; SHA-256: `cd6dc949eb74ba29a14f6ad39b8aca0cec519f2d202470bc4158e31ef0ad7c64`. File bundle được giao ngoài repository.

Để lấy lại lịch sử cũ trên một nhánh riêng:

```sh
git fetch origin backup/integrate-before-redate-20261210
git switch -c recovery/original-dates origin/backup/integrate-before-redate-20261210
```

Nếu đã có checkout của nhánh tích hợp trước lần đổi lịch sử này, lưu thay đổi chưa commit và tạo một nhánh lưu công việc trước khi chuyển sang checkout mới. Có thể giữ nguyên repo cũ và tạo clone riêng để đối chiếu; không dùng pull/merge lịch sử cũ vào nhánh đã tái lập ngày.

## Các nhánh khác

Đợt này cập nhật nhánh tích hợp và công bố nhánh lịch sử mới; các nhánh tính năng và `main` giữ lịch sử cũ. Vì root commit đã đổi hash, `main` cũ và nhánh mới không còn chung commit tổ tiên. Không coi đây là một thay đổi có thể merge bằng PR thông thường vào `main` cũ; chọn quy trình phát hành/default branch phù hợp trước khi làm bước đó.
