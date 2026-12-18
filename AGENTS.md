# Project Conventions for AI Agents (`laundrygo-orders`)

## 1. Repository Layout
- `laundrygo-orders/backend/`: Java 17 + Spring Boot 3.3.5 + Spring Data JPA + MySQL (`./gradlew.bat` on Windows).
- `laundrygo-orders/frontend/`: React 18 + Vite 5 (`npm run dev`, `npm run build`).
- `laundrygo-orders/database/init.sql`: Resets `laundrygo_db` and seeds 3 service types, 6 customers, 22 orders.
- `laundrygo-orders/.env`: Local DB credentials and `LAUNDRYGO_TODAY=2026-12-22` (NEVER commit).
- `docs/SPEC.md`: Functional specification, edge cases, out-of-scope items, and self-decided rules.
- `docs/PLAN.md`: Step-by-step implementation and verification plan.
- `sample-agent.diff`: Read-only reference diff for Section 4.4 review (NEVER modify).

## 2. Language & Naming Rules
- All new file names, Java classes, methods, fields, constants, DTOs, DB tables, DB columns, and JS API helpers MUST be written in meaningful English (`camelCase` in Java/JS, `snake_case` in SQL).
- User-facing UI labels and messages in `frontend/` use Vietnamese consistent with the starter kit.
- Backend API error messages in `ApiException` use clear English.

## 3. Business & System Invariants
- **System date**: Always read `TODAY` via `OrderService.getToday()` (backed by `LAUNDRYGO_TODAY` in `.env`). NEVER call `LocalDate.now()` or hardcode `2026-12-22` in Java/React logic.
- **No hardcoded sample data**: Never hardcode order IDs, customer IDs, service prices, capacities, or dates in business logic. All calculations must read from DB entities (`ServiceType`, `LaundryOrder`, `Customer`).
- **Integer math**: All monetary values (VND) and reward points are integers (`int`).
- **Error responses**: All validation and business-rule errors MUST throw `ApiException(HttpStatus, message)` so `GlobalExceptionHandler` returns JSON `{"error": "..."}`:
  - `400 BAD_REQUEST`: Missing/malformed fields, invalid `YYYY-MM-DD` or non-existent calendar date, invalid enum (`status`, `serviceType`, `paymentMethod`), out-of-range numeric/date values, `from > to`.
  - `404 NOT_FOUND`: Non-existent order, customer, or service type.
  - `409 CONFLICT`: Order status transition violations, `washDate` rule violations, max reschedule limit reached, or insufficient daily machine capacity.

## 4. Database & Migration Rules
- Keep `laundrygo-orders/database/init.sql` synchronized with JPA entities (`RescheduleLog`, new columns on `laundry_orders`).
- Because grading runs against a separate dataset with `spring.jpa.hibernate.ddl-auto=update`, any new columns added to `laundry_orders` MUST have safe SQL defaults/nullability (e.g. nullable `payment_method` or `columnDefinition = "INT NOT NULL DEFAULT 0"` / `"BOOLEAN NOT NULL DEFAULT FALSE"`) so Hibernate schema update succeeds on pre-populated tables.
- Always stop the backend before running `init.sql`, then restart the backend afterwards.

## 5. Git & Build Hygiene
- Never commit `.env`, `backend/build/`, `backend/.gradle/`, `frontend/node_modules/`, `frontend/dist/`, or log files.
- Do not modify `LAUNDRYGO_TODAY` in `.env` or `.env.example`.
- Commit cleanly after each verified milestone.

## 6. Verification Gates (Required After Every Step)
1. Backend compiles and passes tests with JDK 17 (`.\gradlew.bat test` in `laundrygo-orders/backend/`).
2. Frontend builds cleanly (`npm run build` in `laundrygo-orders/frontend/`).
3. Run live backend + MySQL and execute real HTTP requests (`Invoke-RestMethod` / `curl.exe`) covering both success and error status codes (`400`, `404`, `409`), plus check UI behavior.
