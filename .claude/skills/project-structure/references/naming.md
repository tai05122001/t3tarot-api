# Chuẩn đặt tên

Mục tiêu: nhìn tên là biết file thuộc module nào, làm vai trò gì; tìm một khái niệm bằng `grep` là ra đủ API, class, bảng, metric, test. Chỗ ghi **(đề xuất)** chưa được chốt.

## Năm nguyên tắc

1. **Tên nói vai trò.** Hậu tố cho biết lớp (`Controller`, `Api`, `HotPathRepository`...). Lý do: đọc stack trace, log, diff mà không cần mở file.
2. **Code, đường dẫn, tên file dùng tiếng Anh.** Tiếng Việt chỉ dùng trong nội dung tài liệu và skill. Lý do: IDE, `grep`, Sonar và thư viện đều làm việc với tên tiếng Anh; trộn hai ngôn ngữ làm tìm kiếm sót.
3. **Một khái niệm, một tên, dùng xuyên suốt** từ API tới class, bảng, metric (xem Từ điển). Lý do: `grep followup` phải ra mọi thứ liên quan; nếu chỗ gọi `followup`, chỗ gọi `question`, chỗ gọi `followUp` thì tracking đứt.
4. **Không viết tắt**, trừ danh sách cho phép: `id`, `api`, `url`, `uuid`, `llm`, `sse`, `kb` (Card KB), `vnd`, `usd`, `jdbc`, `sql`. Lý do: `rdg`, `fu`, `qt` không ai nhớ nghĩa sau ba tháng.
5. **Không đưa số thứ tự, ngày, tên người vào tên class hay file** (trừ migration). Lý do: `ReadingServiceV2`, `NewReadingController`, `TaiUtils` không nói gì về vai trò và sẽ sai khi code đổi.

## Từ điển thuật ngữ

| Khái niệm | Java | DB | API | Metric, log |
| --- | --- | --- | --- | --- |
| Một lượt xem bài | `Reading` | `reading` | `/readings` | `reading_*`, `readingId` |
| Lá hằng ngày | `kind = DAILY` | `kind = 'DAILY'` | chưa có | `flow="daily"` |
| Trải 1, 3, 5 hoặc 7 lá (trả token) | `kind = SPREAD`, `SpreadType` (`ONE_CARD`, `THREE_CARD`, `FIVE_CARD`, `SEVEN_CARD`) | `kind = 'SPREAD'`, `spread_type` | `POST /readings` | `flow="spread"` |
| Câu hỏi tiếp | `Followup` | `followup` | `/readings/{readingId}/followups` | `followup_*`, `followupId` |
| Token (đơn vị trả phí của người dùng; mã nội bộ `credit`, không lẫn với token của LLM) | `credit`, `CreditApi`, `PricingPolicy` | `credit_wallet`, `credit_ledger`, `user_daily_activity` | `/credits/wallet`, `/credits/ledger` | `credit_*` |
| Ví, sổ cái | `Wallet`, `Ledger` | `credit_wallet`, `credit_ledger` (`entry_type`: `GRANT`, `DEBIT`, `REFUND`, `EXPIRE`, `TOPUP`, `ADJUST`, `REWARD`), `reward_tally` | `/credits/wallet`, `/credits/ledger` | |
| Số câu hỏi trả trước, giá snapshot | `questionLimit`, `creditCost`, `priceVersion` | `question_limit`, `credit_cost`, `price_version` | `questionLimit`, `creditCost` | |
| Duyệt Card KB của ADMIN | `kbadmin` (feature của module `content`) | `card_meaning.status`, `content_version.status` | `/admin/content/versions/...` | |
| Cấu hình LLM provider | `providerconfig` (feature của module `interpretation`) | `llm_provider_config` | `/admin/llm-providers` | |
| Hồ sơ người dùng | `profile` (feature của module `identity`), `ProfileFacade` | `app_user` (`display_name`, `reversal_mode`, `phone_e164`, `avatar_code`, `birth_date`) | `/users/me`, `/users/me/avatars` | |
| Thống kê người dùng | `stats` (feature của module `reading`), `ReadingApi` | | `/users/me/stats` | |
| Lá bài, bộ bài | `Card`, `Deck` | `card`, `deck` | `/cards` (đề xuất) | `cardId`, `deckId` |
| Lá ngược | `isReversed` | `is_reversed` | `isReversed` | |
| Chế độ lá ngược | `ReversalMode` | `reversal_mode` | `reversalMode` | |
| Phiên bản nội dung | `ContentVersion` | `content_version` | | `contentVersion` |
| Hoàn lượt, hoàn token | `refund...` | `credit_refunded_at` | | `followup_refund_total` |
| Lease sinh luận giải | `lease...` | `lease_owner`, `lease_until` | | |

Viết `followup` liền, không `followUp`, không `follow_up`. Thêm khái niệm mới thì thêm dòng vào bảng này trước khi đặt tên ở chỗ khác.

## Java

### Package

- Chữ thường, một từ, số ít, không gạch dưới: `reading`, `followup`, `passwordlogin`, `shared`.
- Module: `identity`, `content`, `credit`, `reading`, `interpretation`, `followup`, `safety`, `privacy`, `audit`, `common`.
- Package con trong module theo hai cấp: `<feature>` (một từ, đặt theo từ điển thuật ngữ, thêm `shared` cho phần dùng chung) rồi thư mục vai trò, chỉ gồm `controller`, `dto`, `service`, `repository`, `entity`, `enumeration`, `policy`, `client`, `config` (xem "Cấu trúc trong module" ở `structure.md`). Trong `common` chia theo nhóm kỹ thuật: `constant`, `error`, `idempotency`, `random`, `security`, `time`, `web`; nhóm đầy thì chia tiếp một cấp theo mối quan tâm (`security/jwt`, `security/ratelimit`), xem mục "Đặt file trong `common`" ở `structure.md`.

### Class theo vai trò

| Vai trò | Package | Tên | Ví dụ | Sai |
| --- | --- | --- | --- | --- |
| Interface công khai của module (chỉ khi module khác cần) | gốc module | `<Module>Api` | `ReadingApi` | `IReadingService`, `ReadingService` |
| Cửa vào của feature | `<feature>/service` | `<Feature>Facade` | `PasswordLoginFacade`, `SessionFacade` | `PasswordLoginService`, `PasswordLoginManager` |
| Use case | `<feature>/service` | động từ + danh từ | `LoginWithPassword`, `RefreshSession`, `DrawDailyCard` | `LoginUseCase`, `DailyCardHandler` |
| Controller | `<feature>/controller` | `<Tên feature hoặc tài nguyên>Controller` | `PasswordLoginController`, `SessionController` | `ApiController`, `AuthController` gom nhiều feature |
| DTO request HTTP | `<feature>/dto/request` | `<Hành động><Tài nguyên>Request` hoặc `<Tài nguyên>Request` | `LoginRequest`, `RefreshTokenRequest` | `LoginDto`, `Req` |
| DTO response HTTP | `<feature>/dto/response` | `<Tài nguyên>Response` | `TokenResponse`, `SessionResponse` | `LoginResult`, `SessionVO` |
| DTO trả ra module khác | gốc module | `<Tài nguyên>View` | `ReadingView` | dùng thẳng entity |
| Domain event | gốc module | `<Tài nguyên><Quá khứ>Event` | `ReadingCompletedEvent` | `ReadingEvent`, `CompleteReading` |
| Entity JPA, record ánh xạ dòng DB | `<feature>/entity` hoặc `shared/entity` | danh từ số ít, khớp tên bảng | `Reading`, `PasswordLogin`, `ActiveSession` | `ReadingEntity`, `Readings` |
| Enum trạng thái | `<feature>/enumeration` hoặc `shared/enumeration` | `<Tài nguyên>Status` | `ReadingStatus`, `AccountStatus` | `Status`, `ReadingState` |
| Enum khác | `<feature>/enumeration` hoặc `shared/enumeration` | danh từ | `SpreadType`, `IdentityProvider` | `Type`, `Mode` |
| Policy, hằng số nghiệp vụ | `<feature>/policy` hoặc `shared/policy` | `<Chủ đề>Policy` | `FollowupPolicy`, `PasswordPolicy` | `Constants`, `AppConfig` |
| Mã lỗi riêng module | `shared/enumeration` | `<Module>ErrorCode` | `IdentityErrorCode`, `ReadingErrorCode` | đặt trong `common` |
| Repository Spring Data | `<feature>/repository` hoặc `shared/repository` | `<Entity>Repository` | `ReadingRepository` | `ReadingDao` |
| Câu ghi nóng `JdbcClient` | `<feature>/repository` hoặc `shared/repository` | `<Entity>HotPathRepository` | `AuthSessionHotPathRepository` | `ReadingJdbc`, `ReadingQuery` |
| Client dịch vụ ngoài, cổng ra | `<feature>/client` | `<Dịch vụ>Client`, hoặc tên vai trò của cổng | `LlmClient`, `GoogleIdTokenVerifier`, `VerificationMailSender` | `LlmHelper` |
| Job định kỳ (đề xuất) | `<feature>/service` | `<Việc>Job` | `PurgeExpiredContentJob`, `StaleFollowupSweepJob` | `Scheduler1` |
| Nghe event (đề xuất) | `<feature>/service` của module nhận | `<Event không hậu tố>Listener` | `ReadingCompletedListener` | `EventHandler` |
| Cấu hình Spring | `<feature>/config` hoặc `shared/config` | `<Chủ đề>Config` | `SessionConfig`, `IdentityConfig` | `Config`, `BeanConfig` |
| Thuộc tính cấu hình | `<feature>/config` hoặc `shared/config` | `<Module>Properties` | `IdentityProperties` | đọc `@Value` rải rác |

Không dùng tiền tố `I` cho interface, không dùng hậu tố `Impl`, `Manager`, `Helper`, `Util`, `Processor` chung chung.

### Method và biến

- Method: động từ, camelCase. Boolean bắt đầu bằng `is`, `has`, `can`.
- Use case có đúng một method công khai tên `execute` (đề xuất). Lý do: tìm `execute(` là ra mọi điểm vào nghiệp vụ.
- Repository Spring Data giữ tiền tố `find`, `exists`, `count`. Repository đường nóng đặt theo ý định nghiệp vụ, trả về kết quả rõ ràng: `insertDailyIfAbsent`, `claimFollowup` (trả `boolean`), `refundFollowup`, `claimInterpretationLease`.
- Biến: danh từ, camelCase. Khi có nhiều ID trong một hàm thì gọi rõ `readingId`, `userId`, không dùng `id`.
- Hậu tố theo kiểu dữ liệu:

| Kiểu | Hậu tố | Ví dụ |
| --- | --- | --- |
| Mốc thời điểm (`Instant`) | `At` | `drawnAt`, `expiresAt` |
| Ngày theo giờ VN (`LocalDate`) | `Date` | `drawDate`, `weekStartDate` |
| Khoảng thời gian (`Duration`) | `Duration` | `leaseDuration` |
| Tiền VND (`long`) | `Vnd` | `priceVnd` |
| Chi phí LLM (`long` micro-USD) | `MicroUsd` | `costMicroUsd` |
| Số lượng | `Count` | `followupCount` |

- Hằng số: `UPPER_SNAKE_CASE`, ví dụ `MAX_PER_READING`.
- Giá trị enum: `UPPER_SNAKE_CASE`, trùng chữ với giá trị `CHECK` trong DB (`INTERPRETING`, `STOPPED_CRISIS`).

## Test

- Class: `<Class được test>Test`. Test đồng thời: `<Class>ConcurrencyTest`. Không đặt `*IT` (surefire không chạy).
- Method: camelCase tiếng Anh mô tả hành vi, dạng `<kết quả>When<điều kiện>`.
  - Đúng: `returnsExistingCardWhenDrawnTwiceSameDay`, `onlyOneClaimSucceedsWhenFiveRequestsRace`, `refundsExactlyOnceWhenLlmFails`.
  - Sai: `test1`, `testDraw`, `shouldWork`, `happyCase`.
  - Lý do: khi test đỏ, tên test đọc lên là biết quy tắc nghiệp vụ nào bị vỡ.
- Nhóm ca bằng `@Nested` theo kịch bản (ví dụ `WhenBalanceInsufficient`), tương ứng "suite theo luồng nghiệp vụ".
- Dữ liệu giả đặt tên theo vai: `USER_A`, `USER_B`, `READING_OF_USER_A`. Không dùng dữ liệu thật.

## Database và migration

Theo quy ước trong ERD:

| Đối tượng | Quy tắc | Ví dụ |
| --- | --- | --- |
| Bảng | snake_case, số ít | `reading`, `credit_ledger` |
| Cột | snake_case | `followup_count` |
| Khoá ngoại | `<bảng>_id` | `reading_id`, `user_id` |
| Mốc thời điểm | `*_at`, kiểu `timestamptz` | `drawn_at` |
| Ngày | `*_date`, kiểu `date` | `draw_date` |
| Boolean | `is_*` | `is_reversed` |
| Tiền | `*_vnd`, `*_micro_usd` | `cost_micro_usd` |
| Index | `ix_<bảng>_<mục đích>` | `ix_reading_purge` |
| Unique index | `ux_<bảng>_<mục đích>` | `ux_reading_daily` |
| Check, khoá ngoại có tên (đề xuất) | `ck_<bảng>_<cột>`, `fk_<bảng>_<bảng tham chiếu>` | `ck_reading_status` |

Migration: `V{n}__{động_từ}_{đối_tượng}.sql`, chữ thường, gạch dưới.

- Đúng: `V3__add_lease_columns_to_reading.sql`, `V4__create_event_publication_table.sql`.
- Sai: `V3__update.sql`, `V3__fix.sql`, `V3__Tai_changes.sql`.
- `n` là số kế tiếp. Hai nhánh cùng tạo một số thì nhánh merge sau đổi số trước khi merge; không sửa migration đã chạy.

## API

- Đường dẫn: danh từ số nhiều, kebab-case, biến đường dẫn ghi rõ (`{readingId}`, không `{id}`).
  - Đúng: `/readings/{readingId}/followups`, `/readings/{readingId}/stream`.
  - Sai: `/getReading`, `/reading/create`, `/readings/{id}/doFollowup`.
- Tiền tố phiên bản `/api/v1`: đề xuất, chưa chốt (xem `client-compatibility`).
- Field JSON và query param: camelCase (`readingId`, `isReversed`).
- Header: `Idempotency-Key`, `X-Request-Id`; header client đề xuất `X-Client-Platform`, `X-App-Version`.
- Mã lỗi trả cho client (đã chốt 18/11/2026): chỉ trả mã, không trả thông báo hay `messageCode`; FE tự parse mã ra câu chữ. Định dạng `error.<nhóm>.<lý do>`: chữ thường, đúng 3 đoạn ngăn bằng dấu chấm, trong mỗi đoạn dùng snake_case (`[a-z]+(_[a-z]+)*`, không số, không gạch ngang). Kiểm bằng `ErrorCodeFormat.isValid`.
  - Mã chung trong `CommonErrorCode`: nhóm là loại lỗi, ví dụ `error.invalid_param.is_missing`, `error.auth.forbidden`, `error.resource.not_found`, `error.server.internal`.
  - Mã nghiệp vụ trong `<Module>ErrorCode` (đề xuất): nhóm là tên khái niệm theo từ điển, ví dụ `error.followup.limit_reached`, `error.reading.not_found`, `error.daily_card.already_drawn`.
  - Lỗi theo tham số: `errors` là `[{field, code}]`, `code` dạng `error.invalid_param.<lý do>` với lý do `is_missing`, `is_invalid`, `invalid_format`, `invalid_type`, `out_of_range`, `length_out_of_range` (ánh xạ trong `ViolationCodes`).
  - Hằng enum trong Java vẫn `UPPER_SNAKE_CASE`: `LIMIT_REACHED("error.followup.limit_reached", ...)`.

## Cấu hình và biến môi trường

- Khoá trong `application.yml` của dự án: `t3tarot.<module>.<khoá-kebab-case>` (đề xuất), ví dụ `t3tarot.followup.max-per-reading`.
- Biến môi trường: `UPPER_SNAKE_CASE`, tiền tố theo nhóm: `DB_`, `LLM_`, `SWAGGER_`, `JWT_`, `CORS_`, `MANAGEMENT_`, `MAIL_`, `APP_`. Mỗi biến mới phải có trong `.env.example` với giá trị giả.

## Observability

- Metric: snake_case, `<chủ đề>_<thứ đo>_<đơn vị>`, theo quy ước Prometheus: bộ đếm kết thúc `_total`, thời gian `_seconds`. Ví dụ `followup_refund_total`, `llm_duration_seconds`.
- Khoá MDC và field log: camelCase, trùng tên biến Java: `requestId`, `userId`, `readingId`, `followupId`. Lý do: cùng một chuỗi tìm được ở log Loki và trong code.
- Không đặt nội dung câu hỏi hay luận giải vào tên metric, label hay khoá log.

## Tài liệu và skill

- `docs/`: giữ nguyên tên tài liệu gốc.
- `docs/changelog/<feature>.md`: tên feature kebab-case tiếng Anh, dùng đúng chữ trong từ điển thuật ngữ (`api-error-and-pagination`, `security-access-control`); mỗi feature một file, không đặt tên theo ngày hay số phiên bản. Mục lục là `docs/changelog/README.md`.
- Skill: thư mục kebab-case tiếng Anh, không chứa tên dự án (`hot-path-sql`). File trong `references/` kebab-case `.md`.

## Tracking

- Đường dẫn đọc thành câu: `identity/passwordlogin/service/LoginWithPassword.java` nghĩa là module identity, tính năng đăng nhập thường, lớp service, nghiệp vụ đăng nhập bằng mật khẩu.
- Khi tạo file, báo cáo cuối task có bảng:

| File | Module | Feature | Lớp | Vai trò |
| --- | --- | --- | --- | --- |
| `identity/passwordlogin/service/LoginWithPassword.java` | identity | passwordlogin | service | Đăng nhập bằng mật khẩu |

- Branch (đề xuất): `feat/<module>-<mo-ta-ngan>`, `fix/<module>-<mo-ta-ngan>`, ví dụ `feat/reading-daily-card`.
- Commit (đề xuất): Conventional Commits, phạm vi là tên module: `feat(reading): add daily card endpoint`, `fix(followup): refund once on llm timeout`. Lý do: `git log --grep "(followup)"` ra mọi thay đổi của một module.
