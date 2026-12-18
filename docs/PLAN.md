# Kế hoạch triển khai theo từng bước (`laundrygo-orders`)

Nguyên tắc thực hiện: làm từng bước nhỏ từ Backend + MySQL đến Frontend, sau mỗi bước đều chạy kiểm chứng thật trên MySQL & HTTP trước khi commit.

## Bước 1: Mục 4.1 – Sửa lỗi lọc đơn, thêm lọc dịch vụ và tính năng Giặt xong
- **Phạm vi**:
  - Backend: sửa `OrderService.listOrders` xử lý chặt `status`, `serviceType`, `washDate` (trả `400` khi sai), cập nhật `OrderController.listOrders`; thêm `POST /api/orders/{id}/ready` (`OrderService.markReady`).
  - Frontend: thêm hàm API `markOrderReady`, cập nhật `fetchOrders` gửi `serviceType`, thêm `<select>` lọc dịch vụ và nút **Giặt xong** cho đơn.
- **Cách kiểm chứng**:
  - Chạy `.\gradlew.bat test` (JDK 17).
  - Chạy backend thật kết nối MySQL và kiểm tra bằng HTTP:
    - `GET /api/orders?status=DONE` -> `400`
    - `GET /api/orders?washDate=2026-13-01` -> `400`
    - `GET /api/orders?serviceType=INVALID` -> `400`
    - `GET /api/orders?status=RECEIVED&serviceType=WASH_FOLD&washDate=2026-12-27` -> `200` đúng 2 đơn (#8, #9)
    - `POST /api/orders/3/ready` -> `200`, `status = READY`, `pickupDeadline = 2026-12-24`
    - `POST /api/orders/2/ready` -> `409` (chưa tới ngày giặt)
    - `POST /api/orders/999/ready` -> `404`
  - Commit tiến độ #1 (mục 4.1).

## Bước 2: Mục 4.2 – Dời lịch giặt có tính phí và lưu lịch sử
- **Phạm vi**:
  - Database & Backend: thêm bảng `reschedule_logs` vào `database/init.sql`; tạo entity `RescheduleLog`, `RescheduleLogRepository`, `RescheduleOrderRequest`; thêm `GET /api/orders/{id}` và `POST /api/orders/{id}/reschedule` với đầy đủ kiểm tra `404`/`400`/`409`, tính phí và ghi lịch sử giao dịch (`@Transactional`).
  - Frontend: thêm nút **Dời lịch** (chọn ngày mới) và vùng xem **Lịch sử dời lịch** tải từ backend, đảm bảo F5 tải lại trang vẫn giữ nguyên lịch sử.
- **Cách kiểm chứng**:
  - Nạp lại `init.sql`, chạy backend và kiểm tra HTTP:
    - Dời 1–2 ngày (#4 hoặc #16), dời >= 3 ngày (#5 sang `2026-12-28` tính phí `24.000`)
    - Vượt sức chứa (#5 sau reset dời sang `2026-12-27` -> `409`)
    - Dời lần 3 (#6 đã dời 2 lần -> `409`)
    - Ngày mới sai (`2026-13-01`, `<= washDate`, `> 5 ngày`) -> `400`
    - Đơn ngày giặt là hôm nay (#1 -> `409`), đơn đã huỷ (#10 -> `409`)
    - `GET /api/orders/{id}` trả đúng lịch sử đã lưu trong MySQL.
  - Commit tiến độ #2 (mục 4.2).

## Bước 3: Mục 4.3 – Khách lấy đồ, điểm thưởng, thất lạc một phần và báo cáo
- **Phạm vi**:
  - Database & Backend: thêm `PaymentMethod` enum, các cột `payment_method`, `partial_loss`, `lost_weight_kg`, `compensation_amount` vào `LaundryOrder` và `init.sql`; thêm `PickupOrderRequest`, `CustomerReportRow`; thêm `POST /api/orders/{id}/pickup` (gồm quy tắc tự quyết thất lạc một phần) và `GET /api/reports/customers`.
  - Frontend: thêm thao tác **Lấy đồ** (chọn `CASH`/`CARD`, tuỳ chọn thất lạc một phần + kg mất), hiển thị thanh toán/phí/điểm, thêm khu vực **Báo cáo theo khách** (`from`, `to`, bảng kết quả) và hiển thị điểm khách hàng.
- **Cách kiểm chứng**:
  - Kiểm tra `ddl-auto=update` hoạt động khi chạy trên dữ liệu chưa có cột mới (như bộ chấm bài của giảng viên).
  - Nạp lại `init.sql` và chạy kiểm thử HTTP thật:
    - Lấy đúng hạn có điểm thưởng (#12: 0 trễ, 0 phí lưu kho, +14 điểm)
    - Lấy trễ 1–2 ngày (#13: trễ 2 ngày, phí 15.000, 0 điểm)
    - Lấy trễ từ 3 ngày (#14: trễ 4 ngày, phí 33.000, 0 điểm)
    - Phí lưu kho chạm trần (#15: trễ 7 ngày, tính 60.000 nhưng thu tối đa bằng `washFee = 40.000`, 0 điểm)
    - Lấy đơn chưa giặt xong (#1 -> `409`), thiếu/sai `paymentMethod` -> `400`
    - Ca thất lạc một phần (trên đơn `READY`: `partialLoss=true, lostWeightKg=2` -> `storageFee=0`, `compensationAmount`, `pointsEarned`)
    - Báo cáo `2026-12-10` đến `2026-12-21` trả đúng 4 dòng theo đề; tham số sai/thiếu/`from > to` -> `400`.
  - Commit tiến độ #3 (mục 4.3).

## Bước 4: Kiểm thử đầu-cuối, phản biện `sample-agent.diff` và hoàn tất `submission.md`
- **Phạm vi**:
  - Chạy `npm run build` trong `frontend/` kiểm tra không lỗi.
  - Mở và phân tích `sample-agent.diff` (không sửa), ghi 3 lỗi vào bảng mục 5 của `submission.md`.
  - Ghi toàn bộ đường dẫn tài liệu, bằng chứng chạy thật (lệnh & kết quả) vào `submission.md`.
  - Kiểm tra `git log --oneline`, `git diff --stat <commit đầu> HEAD`, `git status` sạch và commit hoàn tất `submission.md`.
