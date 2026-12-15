# Kiến trúc

Nguồn: Đặc tả feature MVP (F1–F9, D1–D28), Thiết kế dữ liệu (ERD) và các buổi thảo luận kiến trúc 18/11/2026; cập nhật theo mô hình token đợt 1 (03/12/2026). Chỗ ghi **(đề xuất)** chưa được chốt.

## Đã chốt

| Mục | Quyết định |
| --- | --- |
| Hình dạng deploy | Modular monolith, một deployable Spring Boot |
| Điều phối sinh luận giải | Lease trong PostgreSQL, SSE đọc từ DB, báo bằng `LISTEN/NOTIFY`; không dùng Kafka / RabbitMQ trong MVP |
| Truy cập DB | Hibernate cho CRUD, `JdbcClient` cho đường ghi nóng |
| Migration | Flyway, file SQL |
| Web stack | Spring MVC + virtual threads + `SseEmitter` (đề xuất, chưa xác nhận) |

## Module dự kiến (đề xuất)

Mỗi module là một package con trực tiếp của `vn.t3tarot.api`. Module khác chỉ gọi qua interface công khai hoặc domain event, không đụng repository hay bảng của nhau.

Quy ước cấu trúc (cập nhật theo yêu cầu của chủ dự án: chia theo tính năng trước, vai trò sau; luật bắt buộc ở `.claude/skills/project-structure/references/structure.md`, mục "Cấu trúc trong module"). Modulith coi mọi thứ ở package gốc của module là công khai, mọi package con là nội bộ. Vì vậy:

- Package gốc của module chỉ chứa thứ module khác được dùng: interface công khai `<Module>Api`, record DTO trả ra ngoài và domain event. Chưa có thì để trống.
- Mỗi tính năng một thư mục `<module>/<feature>/` (ví dụ `identity/passwordlogin`, `identity/sociallogin`), bên trong chỉ có các thư mục vai trò: `controller`, `dto` (`request`, `response`), `service`, `repository`, `entity`, `enumeration`, `policy`, `client`, `config`. Phần dùng chung giữa các feature nằm ở `<module>/shared/`.
- Kiểu "Facade + Use case" áp dụng trong từng feature: `controller` gọi `<Feature>Facade` (cửa duy nhất, `public`), Facade gọi các use case package-private (`DrawDailyCard`, `CreateSpread`, `AskFollowup`). `@Transactional` đặt ở use case, vì lời gọi LLM phải nằm ngoài transaction. Feature này chỉ dùng feature khác qua Facade và `dto` của nó.
- Không viết interface + Impl 1-1. Chỉ tạo interface khi có nhiều bản thực thi hoặc cần chặn phụ thuộc (ví dụ `LlmClient`, cổng thanh toán sau MVP).
- Không dùng MapStruct. DTO là `record` với `static from(...)` viết tay; đường ghi nóng map thẳng từ `JdbcClient` ra record.

| Module | Trách nhiệm | Bảng |
| --- | --- | --- |
| `identity` | User, đăng nhập, cài đặt (`reversal_mode`, `question_retention_days`), vai trò, thông tin hồ sơ (`phone_e164`, `avatar_code`, `birth_date`) | `app_user`, `user_identity`, `password_credential`, `auth_session`, `email_verification`, `otp_challenge` (hoãn cùng OTP) |
| `content` | Card KB (catalog, duyệt của ADMIN `kbadmin`, nhập bản nháp `kbimport`), deck, ảnh, content version | `card`, `deck`, `card_image`, `content_version`, `card_meaning` |
| `credit` | Ví token, sổ cái, bảng giá, quyết toán chu kỳ, hoạt động theo ngày | `credit_wallet`, `credit_ledger`, `user_daily_activity` |
| `reading` | Reading, draw engine, trải bài một bước (`spread`), daily, lịch sử, state machine | `reading`, `reading_card`, `reading_content` |
| `interpretation` | Cấu hình LLM provider (`providerconfig`), prompt builder, gọi LLM, validate, lease worker | `llm_provider_config`, `llm_call` |
| `followup` | Hỏi tiếp, hoàn lượt và hoàn token, sweeper | `followup`, `followup_content` |
| `safety` | Classifier khủng hoảng, output filter | `safety_event` |
| `privacy` | Purge, "Xoá ngay" | (xoá `*_content`) |
| `audit` | Nhật ký append-only, product event | `audit_log`, `product_event` |
| `common` | Util, mã lỗi chung, cấu hình kỹ thuật; không có nghiệp vụ; module `OPEN` | không có |

Hướng phụ thuộc (không được có vòng, khai báo ở `allowedDependencies` trong `package-info.java` của từng module): `interpretation` và `followup` phụ thuộc `reading`; `reading`, `interpretation`, `followup` phụ thuộc `content`; `reading` và `identity` phụ thuộc `credit` (trừ, hoàn token; ghi hoạt động khi đăng nhập); `identity` phụ thuộc `reading` (hồ sơ đếm reading qua `ReadingApi`); `privacy` phụ thuộc `reading` và `followup`; mọi module có thể ghi `audit` (trừ `credit` chỉ phụ thuộc `common`). `common` không phụ thuộc module nào. `ModularityTests` kiểm bằng `ApplicationModules.verify()`.

## State machine của reading (D20)

```
CREATED → DRAWN → INTERPRETING → COMPLETED
                      ↓  ↑
                    FAILED          INTERPRETING → STOPPED_CRISIS
```

| Cạnh | Điều kiện guard | Ghi chú |
| --- | --- | --- |
| → DRAWN (SPREAD) | Tx: insert reading + `reading_card` + trừ token (`credit_ledger` DEBIT) | Một bước `POST /readings`; thiếu token thì rollback, không có reading |
| → DRAWN (DAILY) | `INSERT ... ON CONFLICT (user_id, draw_date) DO NOTHING` | Chỉ DAILY, không trừ token |
| CREATED → DRAWN | `WHERE status = 'CREATED' AND user_id = :uid` | Không còn đường nào dẫn tới `CREATED` trong code hiện tại; giữ giá trị trong enum và CHECK |
| DRAWN, FAILED → INTERPRETING | `WHERE status IN ('DRAWN','FAILED') AND interpret_attempts < 2` | Tối đa 2 lần gọi (gốc + retry 1) |
| INTERPRETING → COMPLETED | `WHERE status = 'INTERPRETING'` | `result_source` = LLM, KB_FALLBACK hoặc MIXED |
| INTERPRETING → STOPPED_CRISIS | `WHERE status = 'INTERPRETING'` | Trạng thái cuối; hoàn token (đề xuất) |

Không có API nào dẫn tới: `COMPLETED → INTERPRETING`, `STOPPED_CRISIS → bất kỳ`, `DRAWN → CREATED`. Hỏi tiếp chỉ được khi `COMPLETED`.

State machine của followup: `PENDING → ANSWERED | FAILED`. Hoàn lượt và hoàn token chỉ xảy ra trên cạnh `PENDING → FAILED`, nên đúng một lần.

## Luồng trải 1/3/5/7 lá (một bước, đợt 1)

1. `POST /readings` kèm `Idempotency-Key`, `picked[]` (chỉ số 0–77, không trùng) và `questionLimit` (1..3): một transaction gồm báo giá (`CreditApi.quote`), xáo 78 lá bằng `SecureRandom` trong bộ nhớ, ánh xạ `picked[]` sang lá, tạo reading ở `DRAWN`, ghi `reading_card`, `reading_content` (câu hỏi), rồi trừ token (`CreditApi.charge`). Thứ tự bộ bài không lưu và không trả về client. Classifier khủng hoảng (chưa làm) phải chạy trước bước trừ token.
2. Chưa có bước chọn lá riêng và không còn `reading_shuffle`.
3. `GET /readings/{id}/stream` (SSE, chưa làm): đẩy các lá đã validate có sẵn trong DB, chiếm lease nếu chưa ai sinh luận giải, rồi nghe `LISTEN/NOTIFY` để đẩy tiếp từng lá mới ghi.

Chiếm lease (đề xuất): xem `.claude/skills/hot-path-sql/references/hot-path-sql.md`. Sinh luận giải chạy trên executor tách khỏi request SSE; mỗi lá validate xong ghi DB ngay, nên reconnect nối lại được.

## Ranh giới transaction

- Tạo reading: reading + `reading_card` + trừ token trong một transaction (module `reading` gọi `CreditApi`, câu trừ nằm ở `credit`).
- Gọi LLM nằm ngoài mọi transaction (mỗi lượt 10–30 giây; giữ transaction sẽ cạn connection pool).
- Mỗi lá validate xong ghi bằng một transaction ngắn riêng.
- Hỏi tiếp: tăng `followup_count` và insert `followup` (PENDING) cùng một transaction; gọi LLM ngoài transaction; kết thúc bằng ANSWERED, hoặc FAILED kèm hoàn lượt (và hoàn token nếu có) trong một câu lệnh.
- `spring.jpa.open-in-view=false`. Pool Hikari là giới hạn thật dù bật virtual threads.

## Điểm còn mở ảnh hưởng thiết kế

| Điểm | Ảnh hưởng |
| --- | --- |
| Cột lease (`lease_owner`, `lease_until`) đã có trong `reading` (V5) nhưng chưa dùng | Cần chốt cơ chế lease khi làm luận giải |
| Crypto-shredding cho câu hỏi và luận giải | Backup Postgres không xoá chọn lọc được; phải chốt trước khi viết migration đầu tiên |
| Daily card: gọi LLM khi mở, hay sinh sẵn nhiều biến thể theo `(lá, chiều)` rồi chọn | Ảnh hưởng chi phí token, độ trễ và F1 |
| Các [GIẢ ĐỊNH] của mô hình token (neo chu kỳ ở ngày đăng ký, ngưỡng hoạt động, token miễn phí hết hạn hay cộng dồn, giá, trường hợp hoàn token) | Giá trị trong `t3tarot.credit.*`; đổi hành vi hoàn token cần chốt trước khi nối LLM |
| Liên kết tài khoản cùng email giữa các cách đăng nhập | Cách gộp daily và số dư token |
| Đăng nhập đã chốt trước mắt (18/11/2026): username + mật khẩu (email bắt buộc, xác minh email), Google, Facebook; client lấy ID token, server xác minh rồi cấp JWT riêng. Còn mở: C1 tự build hay C2 Keycloak / C3 managed; LLM provider | Chặn F1, F5; F8 cần viết lại theo cách đăng nhập mới |
| Schema chưa có chỗ cho mật khẩu: `user_identity.provider` chưa có giá trị `PASSWORD`, chưa có cột băm mật khẩu và username | Cần migration; hỏi trước khi viết (`flyway-migration`) |
| Thuật toán băm mật khẩu (giả định Argon2id, chưa xác minh), chính sách mật khẩu, khoá tạm khi đoán sai | Giả định cần xác minh trước khi code `identity` |
| Chống tạo hàng loạt tài khoản để lấy thêm daily card và hạn mức; chống brute force và credential stuffing ở endpoint đăng nhập (chưa có rate limit) | Ảnh hưởng quota và an ninh; cần phương án trước khi mở đăng ký |
| Quên mật khẩu và xác minh email cần kênh gửi email (nhà cung cấp chưa chọn) | Chặn luồng đăng ký bằng username |
| Apple Sign-In: nếu app iOS có social login của bên thứ ba, App Store có thể yêu cầu thêm đăng nhập tương đương (chưa kiểm hướng dẫn hiện hành) | Quyết định trước khi phát hành app iOS |
| Java 21 hay 25 | Virtual thread bị pin khi gặp `synchronized` trên Java 21; từ JDK 24 trở đi đã khắc phục |
