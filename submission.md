# PHIẾU NỘP BÀI – HACKATHON 01

- **Mã đề:** 12
- **Họ và tên:** (Điền họ và tên của bạn trước khi nộp)
- **Lớp:** (Điền lớp của bạn trước khi nộp)
- **Link repository GitHub:** (Điền link repo GitHub sau khi push)
- **Hệ điều hành:** Windows
- **Phiên bản Java, Node.js:** OpenJDK 17.0.21.1 (Eclipse Temurin), Node.js v24.12.0 (npm 11.6.2)

---

## 1. Tài liệu chuẩn bị trước khi giao việc cho agent (mục 4.5)

Ghi đường dẫn các tệp quy ước dự án, đặc tả và kế hoạch trong repository (giảng viên chấm trực tiếp trên các tệp này). Ghi rõ tệp và mục chứa quyết định của bạn về trường hợp đồ giặt bị thất lạc một phần (mục 4.3):

```text
- Quy ước dự án cho agent: AGENTS.md
- Tài liệu đặc tả kỹ thuật, trường hợp biên và phạm vi không làm: docs/SPEC.md
- Kế hoạch triển khai theo từng bước và cách kiểm chứng: docs/PLAN.md
- Quyết định quy tắc tự quyết cho trường hợp đồ giặt bị thất lạc một phần (mục 4.3):
  Tệp docs/SPEC.md, mục "3.3 -> 3. Quy tắc tự quyết: Đồ giặt bị thất lạc một phần (Mục 4.3)"
  (miễn 100% phí lưu kho, hoàn 100% tiền giặt phần kg thất lạc + bồi thường 50% tiền giặt phần mất tối đa bằng washFee,
  giữ quyền tích điểm trên phần đồ giao đủ nếu lấy đúng hạn, kèm lý do và ca kiểm cụ thể).
```

---

## 2. Bằng chứng chạy thật – mục 4.1 (Lọc đơn, lọc theo dịch vụ, giặt xong)

Ghi đầu vào và kết quả chạy thật: ca thành công và ca lỗi (VD: trạng thái sai, ngày giặt sai, lọc dịch vụ kết hợp trạng thái, dịch vụ sai, giặt xong đơn chưa tới ngày giặt, giặt xong đơn không tồn tại).

```shell
# Khởi động backend kết nối MySQL (LAUNDRYGO_TODAY=2026-12-22) và chạy các lệnh kiểm thử thực tế:
curl.exe -s -i -X GET "http://localhost:8080/api/orders?status=DONE"
curl.exe -s -i -X GET "http://localhost:8080/api/orders?washDate=2026-13-01"
curl.exe -s -i -X GET "http://localhost:8080/api/orders?serviceType=INVALID"
curl.exe -s -i -X GET "http://localhost:8080/api/orders?status=RECEIVED&serviceType=WASH_FOLD&washDate=2026-12-27"
curl.exe -s -i -X POST "http://localhost:8080/api/orders/3/ready"
curl.exe -s -i -X POST "http://localhost:8080/api/orders/2/ready"
curl.exe -s -i -X POST "http://localhost:8080/api/orders/12/ready"
curl.exe -s -i -X POST "http://localhost:8080/api/orders/999/ready"
```

```text
--- GET http://localhost:8080/api/orders?status=DONE ---
HTTP/1.1 400
{"error":"status must be RECEIVED, READY, PICKED_UP or CANCELLED"}

--- GET http://localhost:8080/api/orders?washDate=2026-13-01 ---
HTTP/1.1 400
{"error":"washDate is not a valid calendar date"}

--- GET http://localhost:8080/api/orders?serviceType=INVALID ---
HTTP/1.1 400
{"error":"serviceType must be WASH_FOLD, DRY_CLEAN or BEDDING"}

--- GET http://localhost:8080/api/orders?status=RECEIVED&serviceType=WASH_FOLD&washDate=2026-12-27 ---
HTTP/1.1 200
{"orders":[{"id":8,"customer":{"id":2,"name":"Tran Van Hung","points":12},"serviceType":{"id":1,"code":"WASH_FOLD","name":"Wash and Fold","pricePerKg":20000,"dailyCapacityKg":30},"weightKg":12,"washDate":"2026-12-27","washFee":240000,"status":"RECEIVED","rescheduleCount":0,"rescheduleFee":0,"pickupDeadline":null,"storageFee":0,"pointsEarned":0,"pickedUpDate":null},{"id":9,"customer":{"id":3,"name":"Le Minh Chau","points":0},"serviceType":{"id":1,"code":"WASH_FOLD","name":"Wash and Fold","pricePerKg":20000,"dailyCapacityKg":30},"weightKg":15,"washDate":"2026-12-27","washFee":300000,"status":"RECEIVED","rescheduleCount":0,"rescheduleFee":0,"pickupDeadline":null,"storageFee":0,"pointsEarned":0,"pickedUpDate":null}]}

--- POST http://localhost:8080/api/orders/3/ready ---
HTTP/1.1 200
{"order":{"id":3,"customer":{"id":3,"name":"Le Minh Chau","points":0},"serviceType":{"id":1,"code":"WASH_FOLD","name":"Wash and Fold","pricePerKg":20000,"dailyCapacityKg":30},"weightKg":6,"washDate":"2026-12-21","washFee":120000,"status":"READY","rescheduleCount":0,"rescheduleFee":0,"pickupDeadline":"2026-12-24","storageFee":0,"pointsEarned":0,"pickedUpDate":null}}

--- POST http://localhost:8080/api/orders/2/ready ---
HTTP/1.1 409
{"error":"Order cannot be marked ready before its wash date"}

--- POST http://localhost:8080/api/orders/12/ready ---
HTTP/1.1 409
{"error":"Only RECEIVED orders can be marked ready"}

--- POST http://localhost:8080/api/orders/999/ready ---
HTTP/1.1 404
{"error":"Order not found"}
```

---

## 3. Bằng chứng chạy thật – mục 4.2 (Dời lịch và lịch sử)

Ghi các ca: dời 1–2 ngày, dời từ 3 ngày, ngày mới vượt sức chứa, dời lần 3, ngày mới sai, đơn có ngày giặt là hôm nay, đơn đã huỷ, xem lịch sử.

```shell
# Nạp lại database/init.sql, khởi động backend và kiểm thử các ca dời lịch + lịch sử:
curl.exe -s -i -X POST "http://localhost:8080/api/orders/5/reschedule" -H "Content-Type: application/json" -d '{"newWashDate":"2026-12-27"}'
curl.exe -s -i -X POST "http://localhost:8080/api/orders/5/reschedule" -H "Content-Type: application/json" -d '{"newWashDate":"2026-13-01"}'
curl.exe -s -i -X POST "http://localhost:8080/api/orders/5/reschedule" -H "Content-Type: application/json" -d '{"newWashDate":"2026-12-25"}'
curl.exe -s -i -X POST "http://localhost:8080/api/orders/5/reschedule" -H "Content-Type: application/json" -d '{"newWashDate":"2026-12-31"}'
curl.exe -s -i -X POST "http://localhost:8080/api/orders/5/reschedule" -H "Content-Type: application/json" -d '{"newWashDate":"2026-12-28"}'
curl.exe -s -i -X POST "http://localhost:8080/api/orders/16/reschedule" -H "Content-Type: application/json" -d '{"newWashDate":"2026-12-24"}'
curl.exe -s -i -X POST "http://localhost:8080/api/orders/6/reschedule" -H "Content-Type: application/json" -d '{"newWashDate":"2026-12-28"}'
curl.exe -s -i -X POST "http://localhost:8080/api/orders/1/reschedule" -H "Content-Type: application/json" -d '{"newWashDate":"2026-12-24"}'
curl.exe -s -i -X POST "http://localhost:8080/api/orders/10/reschedule" -H "Content-Type: application/json" -d '{"newWashDate":"2026-12-26"}'
curl.exe -s -i -X POST "http://localhost:8080/api/orders/999/reschedule" -H "Content-Type: application/json" -d '{"newWashDate":"2026-12-26"}'
curl.exe -s -i -X GET "http://localhost:8080/api/orders/5"
```

```text
=== Capacity full (#5 -> 2026-12-27) ===
HTTP/1.1 409
{"error":"Daily machine capacity of this service is full on the new day"}

=== Invalid date (#5 -> 2026-13-01) ===
HTTP/1.1 400
{"error":"newWashDate is not a valid calendar date"}

=== Not later (#5 -> 2026-12-25) ===
HTTP/1.1 400
{"error":"newWashDate must be after the current washDate"}

=== More than 5 days (#5 -> 2026-12-31) ===
HTTP/1.1 400
{"error":"One reschedule moves the wash date by at most 5 days"}

=== Reschedule >=3 days (#5 -> 2026-12-28) ===
HTTP/1.1 200
{"order":{"id":5,"customer":{"id":5,"name":"Vo Thu Trang","points":8},"serviceType":{"id":1,"code":"WASH_FOLD","name":"Wash and Fold","pricePerKg":20000,"dailyCapacityKg":30},"weightKg":4,"washDate":"2026-12-28","washFee":80000,"status":"RECEIVED","rescheduleCount":1,"rescheduleFee":24000,"pickupDeadline":null,"storageFee":0,"pointsEarned":0,"pickedUpDate":null},"fee":24000,"history":[{"id":1,"orderId":5,"oldWashDate":"2026-12-25","newWashDate":"2026-12-28","movedDays":3,"fee":24000,"rescheduledDate":"2026-12-22"}]}

=== Reschedule 1-2 days (#16 -> 2026-12-24) ===
HTTP/1.1 200
{"order":{"id":16,"customer":{"id":4,"name":"Pham Quoc Dat","points":25},"serviceType":{"id":1,"code":"WASH_FOLD","name":"Wash and Fold","pricePerKg":20000,"dailyCapacityKg":30},"weightKg":8,"washDate":"2026-12-24","washFee":160000,"status":"RECEIVED","rescheduleCount":2,"rescheduleFee":12000,"pickupDeadline":null,"storageFee":0,"pointsEarned":0,"pickedUpDate":null},"fee":6000,"history":[{"id":2,"orderId":16,"oldWashDate":"2026-12-23","newWashDate":"2026-12-24","movedDays":1,"fee":6000,"rescheduledDate":"2026-12-22"}]}

=== 3rd reschedule (#6) ===
HTTP/1.1 409
{"error":"Maximum reschedule limit (2) reached"}

=== Wash date is TODAY (#1) ===
HTTP/1.1 409
{"error":"The wash date is today or has passed; it cannot be moved"}

=== Cancelled order (#10) ===
HTTP/1.1 409
{"error":"Only RECEIVED orders can be rescheduled"}

=== Not found (#999) ===
HTTP/1.1 404
{"error":"Order not found"}

=== Get history (#5) ===
HTTP/1.1 200
{"history":[{"id":1,"orderId":5,"oldWashDate":"2026-12-25","newWashDate":"2026-12-28","movedDays":3,"fee":24000,"rescheduledDate":"2026-12-22"}],"order":{"id":5,"customer":{"id":5,"name":"Vo Thu Trang","points":8},"serviceType":{"id":1,"code":"WASH_FOLD","name":"Wash and Fold","pricePerKg":20000,"dailyCapacityKg":30},"weightKg":4,"washDate":"2026-12-28","washFee":80000,"status":"RECEIVED","rescheduleCount":1,"rescheduleFee":24000,"pickupDeadline":null,"storageFee":0,"pointsEarned":0,"pickedUpDate":null}}
```

---

## 4. Bằng chứng chạy thật – mục 4.3 (Lấy đồ và báo cáo)

Ghi các ca: lấy đúng hạn có điểm thưởng, lấy trễ 1–2 ngày, lấy trễ từ 3 ngày, phí lưu kho chạm trần, lấy đơn chưa giặt xong, đồ thất lạc một phần (theo quyết định của bạn), báo cáo một khoảng ngày, báo cáo sai tham số.

```shell
# Nạp lại database/init.sql, khởi động backend và kiểm thử báo cáo + lấy đồ + thất lạc một phần:
curl.exe -s -i -X GET "http://localhost:8080/api/reports/customers?from=2026-12-10&to=2026-12-21"
curl.exe -s -i -X GET "http://localhost:8080/api/reports/customers?from=2026-12-10"
curl.exe -s -i -X GET "http://localhost:8080/api/reports/customers?from=2026-13-01&to=2026-12-21"
curl.exe -s -i -X GET "http://localhost:8080/api/reports/customers?from=2026-12-22&to=2026-12-21"
curl.exe -s -i -X POST "http://localhost:8080/api/orders/1/pickup" -H "Content-Type: application/json" -d '{"paymentMethod":"CASH"}'
curl.exe -s -i -X POST "http://localhost:8080/api/orders/999/pickup" -H "Content-Type: application/json" -d '{"paymentMethod":"CASH"}'
curl.exe -s -i -X POST "http://localhost:8080/api/orders/12/pickup" -H "Content-Type: application/json" -d '{}'
curl.exe -s -i -X POST "http://localhost:8080/api/orders/12/pickup" -H "Content-Type: application/json" -d '{"paymentMethod":"MOMO"}'
curl.exe -s -i -X POST "http://localhost:8080/api/orders/12/pickup" -H "Content-Type: application/json" -d '{"paymentMethod":"CARD"}'
curl.exe -s -i -X POST "http://localhost:8080/api/orders/12/ready"
curl.exe -s -i -X POST "http://localhost:8080/api/orders/12/reschedule" -H "Content-Type: application/json" -d '{"newWashDate":"2026-12-25"}'
curl.exe -s -i -X POST "http://localhost:8080/api/orders/13/pickup" -H "Content-Type: application/json" -d '{"paymentMethod":"CASH"}'
curl.exe -s -i -X POST "http://localhost:8080/api/orders/14/pickup" -H "Content-Type: application/json" -d '{"paymentMethod":"CARD"}'
curl.exe -s -i -X POST "http://localhost:8080/api/orders/15/pickup" -H "Content-Type: application/json" -d '{"paymentMethod":"CASH"}'
curl.exe -s -i -X POST "http://localhost:8080/api/orders/3/ready"
curl.exe -s -i -X POST "http://localhost:8080/api/orders/3/pickup" -H "Content-Type: application/json" -d '{"paymentMethod":"CASH","partialLoss":true,"lostWeightKg":6}'
curl.exe -s -i -X POST "http://localhost:8080/api/orders/3/pickup" -H "Content-Type: application/json" -d '{"paymentMethod":"CASH","partialLoss":true,"lostWeightKg":2}'
```

```text
=== Report 2026-12-10..2026-12-21 ===
HTTP/1.1 200
{"to":"2026-12-21","from":"2026-12-10","rows":[{"customerId":1,"customerName":"Nguyen Thi Lan","orderCount":1,"lateOrderCount":0,"totalAmount":150000},{"customerId":2,"customerName":"Tran Van Hung","orderCount":1,"lateOrderCount":1,"totalAmount":81000},{"customerId":5,"customerName":"Vo Thu Trang","orderCount":2,"lateOrderCount":0,"totalAmount":270000},{"customerId":6,"customerName":"Dang Gia Bao","orderCount":1,"lateOrderCount":1,"totalAmount":213000}]}

=== Report missing to ===
HTTP/1.1 400
{"error":"to must be a valid YYYY-MM-DD date"}

=== Report invalid date ===
HTTP/1.1 400
{"error":"from is not a valid calendar date"}

=== Report from > to ===
HTTP/1.1 400
{"error":"from must not be after to"}

=== Pickup RECEIVED (#1) ===
HTTP/1.1 409
{"error":"Only READY orders can be picked up"}

=== Pickup not found (#999) ===
HTTP/1.1 404
{"error":"Order not found"}

=== Pickup missing paymentMethod (#12) ===
HTTP/1.1 400
{"error":"paymentMethod must be CASH or CARD"}

=== Pickup invalid paymentMethod (#12) ===
HTTP/1.1 400
{"error":"paymentMethod must be CASH or CARD"}

=== Pickup on time (#12 CARD) ===
HTTP/1.1 200
{"customerPoints":74,"order":{"id":12,"customer":{"id":6,"name":"Dang Gia Bao","points":74},"serviceType":{"id":1,"code":"WASH_FOLD","name":"Wash and Fold","pricePerKg":20000,"dailyCapacityKg":30},"weightKg":7,"washDate":"2026-12-20","washFee":140000,"status":"PICKED_UP","rescheduleCount":0,"rescheduleFee":0,"pickupDeadline":"2026-12-22","storageFee":0,"pointsEarned":14,"pickedUpDate":"2026-12-22","paymentMethod":"CARD","partialLoss":false,"lostWeightKg":0,"compensationAmount":0}}

=== Ready after PICKED_UP (#12) ===
HTTP/1.1 409
{"error":"Only RECEIVED orders can be marked ready"}

=== Reschedule after PICKED_UP (#12) ===
HTTP/1.1 409
{"error":"Only RECEIVED orders can be rescheduled"}

=== Pickup late 2d (#13 CASH) ===
HTTP/1.1 200
{"customerPoints":40,"order":{"id":13,"customer":{"id":1,"name":"Nguyen Thi Lan","points":40},"serviceType":{"id":2,"code":"DRY_CLEAN","name":"Dry Clean","pricePerKg":45000,"dailyCapacityKg":12},"weightKg":3,"washDate":"2026-12-18","washFee":135000,"status":"PICKED_UP","rescheduleCount":0,"rescheduleFee":0,"pickupDeadline":"2026-12-20","storageFee":15000,"pointsEarned":0,"pickedUpDate":"2026-12-22","paymentMethod":"CASH","partialLoss":false,"lostWeightKg":0,"compensationAmount":0}}

=== Pickup late 4d (#14 CARD) ===
HTTP/1.1 200
{"customerPoints":12,"order":{"id":14,"customer":{"id":2,"name":"Tran Van Hung","points":12},"serviceType":{"id":3,"code":"BEDDING","name":"Bedding","pricePerKg":30000,"dailyCapacityKg":20},"weightKg":6,"washDate":"2026-12-16","washFee":180000,"status":"PICKED_UP","rescheduleCount":0,"rescheduleFee":0,"pickupDeadline":"2026-12-18","storageFee":33000,"pointsEarned":0,"pickedUpDate":"2026-12-22","paymentMethod":"CARD","partialLoss":false,"lostWeightKg":0,"compensationAmount":0}}

=== Pickup capped storageFee (#15 CASH) ===
HTTP/1.1 200
{"customerPoints":0,"order":{"id":15,"customer":{"id":3,"name":"Le Minh Chau","points":0},"serviceType":{"id":1,"code":"WASH_FOLD","name":"Wash and Fold","pricePerKg":20000,"dailyCapacityKg":30},"weightKg":2,"washDate":"2026-12-13","washFee":40000,"status":"PICKED_UP","rescheduleCount":0,"rescheduleFee":0,"pickupDeadline":"2026-12-15","storageFee":40000,"pointsEarned":0,"pickedUpDate":"2026-12-22","paymentMethod":"CASH","partialLoss":false,"lostWeightKg":0,"compensationAmount":0}}

=== Mark #3 ready for partial loss test ===
HTTP/1.1 200
{"order":{"id":3,"customer":{"id":3,"name":"Le Minh Chau","points":0},"serviceType":{"id":1,"code":"WASH_FOLD","name":"Wash and Fold","pricePerKg":20000,"dailyCapacityKg":30},"weightKg":6,"washDate":"2026-12-21","washFee":120000,"status":"READY","rescheduleCount":0,"rescheduleFee":0,"pickupDeadline":"2026-12-24","storageFee":0,"pointsEarned":0,"pickedUpDate":null,"paymentMethod":null,"partialLoss":false,"lostWeightKg":0,"compensationAmount":0}}

=== Partial loss invalid lostWeightKg=6 (#3) ===
HTTP/1.1 400
{"error":"lostWeightKg must be a whole number from 1 to less than order weightKg"}

=== Partial loss valid lostWeightKg=2 (#3) ===
HTTP/1.1 200
{"customerPoints":8,"order":{"id":3,"customer":{"id":3,"name":"Le Minh Chau","points":8},"serviceType":{"id":1,"code":"WASH_FOLD","name":"Wash and Fold","pricePerKg":20000,"dailyCapacityKg":30},"weightKg":6,"washDate":"2026-12-21","washFee":120000,"status":"PICKED_UP","rescheduleCount":0,"rescheduleFee":0,"pickupDeadline":"2026-12-24","storageFee":0,"pointsEarned":8,"pickedUpDate":"2026-12-22","paymentMethod":"CASH","partialLoss":true,"lostWeightKg":2,"compensationAmount":60000}}
```

---

## 5. Phản biện mã agent – mục 4.4 (`sample-agent.diff`)

| STT | Đoạn mã lỗi | Hậu quả khi chạy thật (ví dụ bằng dữ liệu mẫu) | Cách sửa đúng |
|---|---|---|---|
| 1 | `OrderService.markReady` (dòng 260–263): `long daysUntilWash = ChronoUnit.DAYS.between(order.getWashDate(), today); if (daysUntilWash > 0) { throw new ApiException(HttpStatus.CONFLICT, ...); }` | Đảo ngược điều kiện `washDate <= TODAY`: vì `between(washDate, today) = today - washDate`, mọi đơn đã qua ngày giặt cho ra giá trị dương và bị chặn `409`, còn đơn chưa tới ngày giặt lại cho ra giá trị âm và qua được. VD dữ liệu mẫu (`TODAY = 2026-12-22`): đơn `#3` (`washDate = 2026-12-21`) cho `daysUntilWash = 1 > 0` nên bị từ chối `409` dù hợp lệ; ngược lại đơn `#2` (`washDate = 2026-12-24`) cho `daysUntilWash = -2 <= 0` nên bị đánh dấu `READY` sai quy tắc. | Thay bằng `if (order.getWashDate().isAfter(today)) { throw new ApiException(HttpStatus.CONFLICT, "Order cannot be marked ready before its wash date"); }`. |
| 2 | `OrderService.rescheduleOrder` (dòng 292–295): `int fee = LOW_DAILY_HOLDING_FEE * movedDays; if (movedDays > LOW_FEE_DAYS) { fee += HIGH_DAILY_HOLDING_FEE * (movedDays - LOW_FEE_DAYS); }` | Nhân `6.000` cho tất cả `movedDays` ngày rồi cộng thêm `9.000 * (movedDays - 1)`, dẫn đến thu trùng `6.000` ở mọi ngày từ ngày thứ 2 trở đi. VD dữ liệu mẫu: dời đơn `#5` (`washDate = 2026-12-25`) sang `2026-12-28` (`movedDays = 3`), code sai tính `6.000 * 3 + 9.000 * 2 = 36.000` VND thay vì đúng công thức `6.000 + 2 * 9.000 = 24.000` VND (lệch +12.000 VND). | Chỉ tính `6.000` cho ngày đầu tiên: `int fee = LOW_DAILY_HOLDING_FEE + HIGH_DAILY_HOLDING_FEE * Math.max(0, movedDays - LOW_FEE_DAYS);`. |
| 3 | `OrderService.rescheduleOrder` (dòng 270–290): thiếu kiểm tra trạng thái `order.getStatus() != OrderStatus.RECEIVED`. | Cho phép dời lịch các đơn không ở trạng thái `RECEIVED` nếu `washDate > TODAY`. VD dữ liệu mẫu (`TODAY = 2026-12-22`): đơn `#10` đang ở trạng thái `CANCELLED` (`washDate = 2026-12-25`, `rescheduleCount = 0`), khi gọi `POST /api/orders/10/reschedule` với `newWashDate = 2026-12-26`, hệ thống vẫn trả `200 OK`, đổi `washDate`, cộng `rescheduleFee = 6.000` và ghi `reschedule_logs` cho đơn đã huỷ thay vì trả `409`. | Thêm kiểm tra ngay sau `findOrder(orderId)`: `if (order.getStatus() != OrderStatus.RECEIVED) { throw new ApiException(HttpStatus.CONFLICT, "Only RECEIVED orders can be rescheduled"); }`. |

---

## 6. Git, phạm vi sửa và build (mục 4.5)

Dán kết quả `git log --oneline`, `git diff --stat <commit đầu> HEAD`, `git status` và `npm run build` (trong `frontend/`). Ghi 1–2 câu nhận xét: có tệp nào bị sửa ngoài phạm vi không.

```text
$ npm run build (trong laundrygo-orders/frontend/)
> laundrygo-frontend@1.0.0 build
> vite build

vite v5.4.21 building for production...
transforming...
✓ 32 modules transformed.
rendering chunks...
computing gzip size...
dist/index.html                   0.42 kB │ gzip:  0.29 kB
dist/assets/index-D0vnF8B5.css    1.10 kB │ gzip:  0.52 kB
dist/assets/index-DWJ5vUNU.js   153.82 kB │ gzip: 49.12 kB
✓ built in 1.99s

$ git log --oneline (trước commit hoàn tất submission.md)
06316bc feat(pickup): add pickup flow, reward points, partial-loss rule, and customer report
94633e9 feat(reschedule): add reschedule with holding fee, capacity checks, and history logs
cb755ef feat(orders): fix filter validation, add serviceType filter and mark-ready flow
c8ff48d docs: add agent conventions, specification, and step-by-step plan
e214470 chore: initial starter-kit

$ git diff --stat e214470 HEAD
 AGENTS.md                                          |  39 +++
 docs/PLAN.md                                       |  56 ++++
 docs/SPEC.md                                       | 156 +++++++++++
 .../com/laundrygo/controller/OrderController.java  |  30 ++-
 .../com/laundrygo/controller/ReportController.java |  28 ++
 .../java/com/laundrygo/dto/CustomerReportRow.java  |  28 ++
 .../java/com/laundrygo/dto/PickupOrderRequest.java |  16 ++
 .../java/com/laundrygo/dto/RescheduleOrderRequest.java  |   8 +
 .../java/com/laundrygo/model/LaundryOrder.java     |  25 ++
 .../java/com/laundrygo/model/PaymentMethod.java    |   6 +
 .../java/com/laundrygo/model/RescheduleLog.java    |  51 ++++
 .../repository/RescheduleLogRepository.java        |   9 +
 .../java/com/laundrygo/service/OrderService.java   | 261 +++++++++++++++++-
 laundrygo-orders/database/init.sql                 |  15 ++
 laundrygo-orders/frontend/src/App.jsx              | 299 ++++++++++++++++++++-
 laundrygo-orders/frontend/src/api/ordersApi.js     |  26 +-
 laundrygo-orders/frontend/src/styles.css           |   4 +-
 submission.md                                      |   4 +-
 18 files changed, 1044 insertions(+), 17 deletions(-)

Nhận xét phạm vi sửa: Không có tệp nào bị sửa ngoài phạm vi yêu cầu; toàn bộ thay đổi chỉ nằm trong tài liệu chuẩn bị (AGENTS.md, docs/), mã nguồn backend/frontend, database/init.sql và submission.md. Các tệp sample-agent.diff, .env, .env.example, .gitignore và thư mục build/node_modules/.gradle đều nguyên vẹn hoặc được bỏ qua đúng quy tắc Git.
```
