# Đặc tả kỹ thuật hệ thống `laundrygo-orders`

## 1. Tổng quan & Quy ước nền
- Hệ thống quản lý đơn giặt là **LaundryGo** gồm Backend (Java 17, Spring Boot 3, MySQL, cổng `8080`) và Frontend (React + Vite, cổng `5173`).
- **Ngày hệ thống (`TODAY`)**: đọc từ `LAUNDRYGO_TODAY` trong `.env` (mặc định `2026-12-22`). Không dùng `LocalDate.now()`.
- **Trạng thái đơn (`OrderStatus`)**: `RECEIVED`, `READY`, `PICKED_UP`, `CANCELLED`.
- **Tiền và điểm thưởng**: số nguyên (`int`), đơn vị VND.
- **Phí giữ đồ (`holdingFee(days)`)**:
  - Với `days <= 0`: `0`.
  - Với `days >= 1`: ngày đầu tiên `6.000`, mỗi ngày tiếp theo (từ ngày thứ 2) `9.000` => `6000 + 9000 * (days - 1)`.
  - Ví dụ: 1 ngày = `6.000`, 2 ngày = `15.000`, 3 ngày = `24.000`, 4 ngày = `33.000`.
- **Sức chứa máy mỗi ngày**: tổng `weightKg` của các đơn cùng `serviceType` và cùng `washDate` (loại trừ đơn `CANCELLED`; khi dời lịch không tính chính đơn đang dời). Tổng bằng đúng `dailyCapacityKg` vẫn hợp lệ.
- **Định dạng lỗi**: `{"error": "<message>"}` với mã `400` (dữ liệu sai), `404` (không tìm thấy), `409` (vi phạm trạng thái hoặc quy tắc nghiệp vụ).

---

## 2. Chức năng đã có (phải giữ nguyên hành vi hợp lệ)
- `GET /api/health` -> `{"ok": true, "today": "..."}`
- `GET /api/service-types` -> `{"serviceTypes": [...]}`
- `GET /api/customers` -> `{"customers": [...]}`
- `GET /api/orders` -> `{"orders": [...]}` sắp xếp `id` tăng dần.
- `POST /api/orders` -> nhận `{ customerId, serviceType, weightKg, washDate }`, kiểm tra dữ liệu, sức chứa, tạo đơn `RECEIVED` với `washFee = weightKg * pricePerKg`.

---

## 3. Yêu cầu chi tiết & Trường hợp biên

### 3.1. Mục 4.1 – Sửa lỗi lọc đơn, lọc theo dịch vụ và giặt xong
1. **Lọc danh sách đơn (`GET /api/orders`)**:
   - Query params tuỳ chọn: `status`, `serviceType`, `washDate`.
   - Giá trị rỗng (`""`) được coi như không lọc.
   - `status` khác rỗng và không thuộc `{RECEIVED, READY, PICKED_UP, CANCELLED}` -> **`400`**.
   - `serviceType` khác rỗng và không thuộc `{WASH_FOLD, DRY_CLEAN, BEDDING}` -> **`400`**.
   - `washDate` khác rỗng và không đúng định dạng `YYYY-MM-DD` hoặc ngày không tồn tại trên lịch (VD: `2026-13-01`, `2026-02-30`) -> **`400`**.
   - Kết hợp đồng thời 1, 2 hoặc cả 3 bộ lọc bằng phép AND, giữ nguyên sắp xếp `id` tăng dần.
   - **Frontend**: thêm ô `<select>` chọn loại dịch vụ (`Tất cả dịch vụ`, `WASH_FOLD`, `DRY_CLEAN`, `BEDDING`) trong thanh lọc.

2. **Đánh dấu giặt xong (`POST /api/orders/{id}/ready`)**:
   - Không tìm thấy đơn `{id}` -> **`404`**.
   - Trạng thái hiện tại khác `RECEIVED` (`READY`, `PICKED_UP`, `CANCELLED`) -> **`409`**.
   - Chưa tới ngày giặt (`washDate > TODAY`) -> **`409`**. (`washDate <= TODAY` là hợp lệ, gồm cả `washDate == TODAY`).
   - Thành công: chuyển `status = READY`, đặt `pickupDeadline = TODAY + 2` ngày, lưu DB và trả `200` `{"order": ...}`.
   - **Frontend**: mỗi đơn có nút **Giặt xong** (hiển thị cho đơn `RECEIVED`, thao tác gọi API và hiển thị banner kết quả/lỗi).

---

### 3.2. Mục 4.2 – Dời lịch giặt có tính phí và lưu lịch sử
1. **Lược đồ CSDL mới**:
   - Bảng `reschedule_logs`:
     - `id BIGINT AUTO_INCREMENT PRIMARY KEY`
     - `order_id BIGINT NOT NULL` (FK -> `laundry_orders.id`)
     - `old_wash_date DATE NOT NULL`
     - `new_wash_date DATE NOT NULL`
     - `moved_days INT NOT NULL`
     - `fee INT NOT NULL`
     - `rescheduled_date DATE NOT NULL` (lưu `TODAY`)
2. **Xem chi tiết và lịch sử dời lịch (`GET /api/orders/{id}`)**:
   - Không tìm thấy đơn -> **`404`**.
   - Trả `200` `{"order": ..., "history": [...]}` với `history` sắp xếp theo `id` tăng dần.
3. **Dời lịch đơn (`POST /api/orders/{id}/reschedule`)**:
   - Payload JSON: `{ "newWashDate": "YYYY-MM-DD" }`.
   - Thứ tự kiểm tra và mã lỗi:
     1. Tìm đơn theo `id`: không tồn tại -> **`404`**.
     2. `order.status != RECEIVED` (gồm `READY`, `PICKED_UP`, `CANCELLED`) -> **`409`**.
     3. Kiểm tra `newWashDate`: thiếu, sai định dạng `YYYY-MM-DD`, hoặc ngày không có thật -> **`400`**.
     4. `newWashDate` phải muộn hơn `order.washDate` hiện tại (`!newWashDate.isAfter(oldWashDate)`) -> **`400`**.
     5. `movedDays = newWashDate - oldWashDate`; nếu `movedDays > 5` -> **`400`**.
     6. Đơn đã tới hoặc quá ngày giặt (`!oldWashDate.isAfter(TODAY)`, tức `washDate <= TODAY`) -> **`409`**.
     7. `order.rescheduleCount >= 2` (lần thứ 3 trở đi) -> **`409`**.
     8. Kiểm tra sức chứa dịch vụ vào `newWashDate` (bỏ qua đơn `CANCELLED` và chính đơn đang dời): vượt `dailyCapacityKg` -> **`409`**.
   - Xử lý thành công (`@Transactional`):
     - `fee = holdingFee(movedDays)`.
     - Cập nhật `order.washDate = newWashDate`, `order.rescheduleCount += 1`, `order.rescheduleFee += fee`.
     - Thêm 1 bản ghi vào `reschedule_logs`.
     - Trả `200` `{"order": savedOrder, "fee": fee, "history": [...]}`.
   - **Frontend**:
     - Mỗi đơn `RECEIVED` có nút **Dời lịch** (cho phép chọn ngày mới và xác nhận).
     - Mỗi đơn có nút **Lịch sử** để xem danh sách các lần dời lịch đọc trực tiếp từ API/MySQL (tải lại trang vẫn còn nguyên).

---

### 3.3. Mục 4.3 – Khách lấy đồ, điểm thưởng, quy tắc tự quyết và báo cáo theo khách

1. **Lược đồ CSDL bổ sung trên `laundry_orders`**:
   - `payment_method VARCHAR(20) NULL` (`CASH` hoặc `CARD`)
   - `partial_loss BOOLEAN NOT NULL DEFAULT FALSE`
   - `lost_weight_kg INT NOT NULL DEFAULT 0`
   - `compensation_amount INT NOT NULL DEFAULT 0`

2. **Lấy đồ (`POST /api/orders/{id}/pickup`)**:
   - Payload JSON:
     - `paymentMethod`: bắt buộc (`"CASH"` hoặc `"CARD"`).
     - `partialLoss`: tuỳ chọn (`boolean`, mặc định `false`).
     - `lostWeightKg`: tuỳ chọn (`Integer`, chỉ dùng khi `partialLoss = true`).
   - Kiểm tra & trường hợp biên:
     1. Không tìm thấy đơn -> **`404`**.
     2. `order.status != READY` (`RECEIVED`, `PICKED_UP`, `CANCELLED`) -> **`409`**.
     3. `paymentMethod` thiếu hoặc không thuộc `{"CASH", "CARD"}` -> **`400`**.
     4. Nếu `partialLoss == true`: `lostWeightKg` bắt buộc là số nguyên thoả `1 <= lostWeightKg < order.weightKg`; nếu thiếu hoặc ngoài khoảng -> **`400`**. Nếu `partialLoss` không bật (`false`/null) mà gửi `lostWeightKg > 0` -> **`400`**.
   - Tính toán khi lấy đồ bình thường (`partialLoss == false`):
     - `lateDays = max(0, TODAY - pickupDeadline)` (nếu `TODAY <= pickupDeadline` thì `lateDays = 0`).
     - `storageFee = (lateDays == 0) ? 0 : min(order.washFee, holdingFee(lateDays))`.
     - `pointsEarned = (lateDays == 0) ? (order.washFee / 10000) : 0`.
     - `compensationAmount = 0`, `lostWeightKg = 0`.
   - Cập nhật & trả về (`@Transactional`):
     - Cộng `pointsEarned` vào `customer.points`.
     - Lưu `paymentMethod`, `storageFee`, `pointsEarned`, `partialLoss`, `lostWeightKg`, `compensationAmount`, đặt `status = PICKED_UP`, `pickedUpDate = TODAY`.
     - Trả `200` `{"order": savedOrder, "customerPoints": customer.points}`.
     - Đơn đã `PICKED_UP` không thể gọi lại `ready`, `reschedule`, hoặc `pickup` (đều trả **`409`**).

3. **Quy tắc tự quyết: Đồ giặt bị thất lạc một phần (Mục 4.3)**:
   - **Câu hỏi**: Khi khách đến lấy đơn hàng ở trạng thái `READY` nhưng tiệm làm thất lạc một phần đồ trong đơn, hệ thống xử lý giảm tiền/bồi thường, phí lưu kho và điểm thưởng như thế nào?
   - **Quyết định**:
     - Cho phép nhân viên đánh dấu tuỳ chọn `partialLoss = true` và nhập `lostWeightKg` (`1 <= lostWeightKg < order.weightKg`) ngay tại thao tác lấy đồ (`POST /api/orders/{id}/pickup`). Lấy đồ bình thường chỉ cần gửi `paymentMethod`.
     - **Miễn 100% phí lưu kho**: `storageFee = 0` (dù nhận trễ hạn, vì lỗi thiếu đồ thuộc về tiệm).
     - **Giảm tiền & bồi thường (`compensationAmount`)**: hoàn 100% tiền giặt của số kg bị thất lạc và bồi thường thêm 50% tiền giặt phần bị thất lạc (chia nguyên VND), tổng khấu trừ tối đa không vượt quá `washFee`:
       - `lostWashFee = lostWeightKg * serviceType.pricePerKg`
       - `compensationAmount = min(order.washFee, lostWashFee + lostWashFee / 2)`
       - Tổng tiền thực thu của đơn = `washFee + rescheduleFee + storageFee - compensationAmount`.
     - **Điểm thưởng (`pointsEarned`)**: vẫn giữ quyền tích điểm trên phần đồ giao đủ nếu khách lấy đúng hạn (`lateDays == 0`):
       - `remainingWashFee = order.washFee - lostWashFee`
       - `pointsEarned = (lateDays == 0) ? (remainingWashFee / 10000) : 0`.
   - **Lý do**:
     - Khách không phải trả tiền cho phần đồ bị mất và nhận thêm 50% giá trị tiền giặt phần mất như khoản thiện chí bồi thường, đồng thời không bị phạt phí lưu kho khi tiệm gặp sự cố kiểm đồ.
     - Vẫn giữ nguyên cột `washFee` gốc để đối soát doanh thu ban đầu, tách riêng `compensationAmount` minh bạch, tất cả phép tính đều là số nguyên VND và tương thích hoàn toàn với báo cáo doanh thu.
   - **Ca kiểm (Test case)**:
     - Đơn #12 (`WASH_FOLD`, 7 kg, `pricePerKg = 20.000`, `washFee = 140.000`, `rescheduleFee = 0`, `pickupDeadline = 2026-12-22`, khách #6 đang có `60` điểm).
     - Tại `TODAY = 2026-12-22` (`lateDays = 0`), lấy đồ với `paymentMethod = "CASH"`, `partialLoss = true`, `lostWeightKg = 2`:
       - `storageFee = 0`
       - `lostWashFee = 2 * 20.000 = 40.000`
       - `compensationAmount = min(140.000, 40.000 + 20.000) = 60.000`
       - `pointsEarned = (140.000 - 40.000) / 10.000 = 10` điểm
       - Khách #6 tăng điểm từ `60` lên `70`
       - Tiền thực thu của đơn #12 = `140.000 + 0 + 0 - 60.000 = 80.000 VND`.

4. **Báo cáo theo khách theo ngày lấy đồ (`GET /api/reports/customers?from=YYYY-MM-DD&to=YYYY-MM-DD`)**:
   - Thiếu `from` hoặc `to`, sai định dạng/ngày không tồn tại, hoặc `from > to` -> **`400`**.
   - Chỉ lấy các đơn có `status == PICKED_UP` và `from <= pickedUpDate <= to` (tính cả 2 đầu mút).
   - Gom nhóm theo khách hàng; chỉ đưa vào báo cáo khách có ít nhất 1 đơn thoả điều kiện.
   - Mỗi dòng gồm:
     - `customerId`
     - `customerName`
     - `orderCount`: số đơn đã lấy trong khoảng
     - `lateOrderCount`: số đơn có `pickedUpDate > pickupDeadline`
     - `totalAmount`: tổng `washFee + rescheduleFee + storageFee - compensationAmount` của các đơn đó (khi không có thất lạc thì chính là `washFee + rescheduleFee + storageFee`).
   - Sắp xếp theo `customerId` tăng dần. Không xếp hạng.
   - **Frontend**: thêm khu vực **Báo cáo theo khách** gồm 2 ô chọn ngày `Từ ngày`, `Đến ngày`, nút **Xem báo cáo** và bảng kết quả; đồng thời hiển thị thông tin điểm thưởng khách hàng và các cột phí/thanh toán/điểm trên bảng đơn.

---

## 4. Phạm vi không làm (Out of Scope)
- Không xây dựng đăng nhập, phân quyền tài khoản nhân viên/khách hàng.
- Không thêm API huỷ đơn (`CANCELLED`), sửa số kg/loại dịch vụ của đơn đã tạo, hoặc xoá đơn.
- Không tích hợp cổng thanh toán trực tuyến (chỉ ghi nhận `CASH` hoặc `CARD`).
- Không phân trang, không xuất CSV/PDF, không hỗ trợ đa tiền tệ.
- Không sửa `sample-agent.diff` và không đổi `LAUNDRYGO_TODAY=2026-12-22`.
