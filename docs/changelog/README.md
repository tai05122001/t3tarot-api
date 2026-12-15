# Changelog theo feature

Mỗi file mô tả trạng thái hiện hành của một feature và được sửa đè khi feature đổi; lịch sử xem bằng git. Quy ước: `.claude/skills/changelog/references/changelog.md`.

| Feature | Mô tả | Cập nhật lần cuối |
| --- | --- | --- |
| [api-error-and-pagination](api-error-and-pagination.md) | Mã lỗi, `ProblemDetail`, phân trang offset, `Idempotency-Key` | 2026-11-21 |
| [card-kb](card-kb.md) | Bảng `card`, `deck`, `content_version`, `card_meaning` (cột `senses`); seed 78 lá và 1 deck; `ContentApi`; script nhập bản nháp KB (xong ở `DRAFT`, duyệt qua card-kb-admin) | 2026-12-03 |
| [card-kb-admin](card-kb-admin.md) | API ADMIN duyệt từng đoạn và đồng loạt Card KB, xem độ phủ, kích hoạt `content_version` (`/admin/content/versions/**`); không migration | 2026-12-03 |
| [credit-wallet](credit-wallet.md) | Migration `V7`, `V11`, `V12`: ví token, sổ cái chỉ-ghi-thêm (có loại `REWARD`, `reward_tally`), hoạt động theo ngày, chỉnh bảng `reading`; `CreditApi` (`quote`, `charge`, `refund`, `reward`); `GET /credits/wallet`, `GET /credits/ledger` | 2026-12-10 |
| [daily-card](daily-card.md) | `POST /readings/daily`: lấy hoặc bốc lá daily (miễn phí, không trừ token), bảng `reading` và `audit_log`, `AuditApi` | 2026-12-03 |
| [docker-postgres](docker-postgres.md) | Image PostgreSQL dev (Dockerfile, postgresql.conf) và compose | 2026-11-18 |
| [identity-profile](identity-profile.md) | `GET /users/me`, `PATCH /users/me`, `GET /users/me/avatars`: hồ sơ, tên hiển thị, chế độ lá ngược (`OFF`, `BLOCKED`; `OPPOSITE` bị từ chối `422`), số điện thoại liên hệ, avatar, ngày sinh, cung hoàng đạo suy ra; mã lỗi `error.profile.reversal_mode_unsupported`; `identity` phụ thuộc `reading`; migration `V14` (3 cột nullable); biến `PROFILE_AVATAR_CODES` | 2026-12-15 |
| [identity-authentication](identity-authentication.md) | Đăng ký, đăng nhập mật khẩu và Google, refresh và thu hồi token, quản lý phiên, xác minh email (mail SMTP, trang `/auth/email/verify-page`), ghi hoạt động theo ngày | 2026-12-14 |
| [llm-provider-config](llm-provider-config.md) | Migration `V8`: bảng `llm_provider_config`; `GET /admin/llm-providers`, `PUT /admin/llm-providers/{code}` (chỉ ADMIN); quy tắc `/admin/**` trong `SecurityConfig` | 2026-12-03 |
| [mission-config](mission-config.md) | Migration `V13`: bảng cấu hình nhiệm vụ kiếm token có version bất biến (`mission_definition*`, `mission_settings*`) và seed dev; chưa có module `mission` | 2026-12-10 |
| [module-skeleton](module-skeleton.md) | Khung 9 module Spring Modulith (thêm `credit`) và ranh giới phụ thuộc | 2026-12-03 |
| [reading-stats](reading-stats.md) | `GET /users/me/stats`: số reading, chuỗi ngày daily, số câu hỏi tiếp, số ngày thành viên, tỉ lệ chủ đề, lá hay gặp; `ReadingApi.countReadings`; không migration | 2026-12-14 |
| [object-storage](object-storage.md) | Nền tảng lưu trữ object chuẩn S3 trong `common/storage` (presigned upload/download, head, delete); mặc định tắt, chưa có endpoint, chưa dùng cho nghiệp vụ | 2026-12-15 |
| [reading-history](reading-history.md) | `GET /readings` (lịch sử phân trang) và `GET /readings/{readingId}` (xem lại reading, lá đã bốc, nội dung còn hạn lưu); hỗ trợ trải 1 và 7 lá | 2026-12-03 |
| [schema-remaining-tables](schema-remaining-tables.md) | Migration `V9`: bảng `followup`, `followup_content`, `safety_event`, `product_event`, `card_image`, FK `llm_call.followup_id` | 2026-12-03 |
| [security-access-control](security-access-control.md) | Spring Security: JWT resource server, CORS, header, management port; quyết định đăng nhập | 2026-12-14 |
| [spread-reading](spread-reading.md) | `POST /readings`: trải 1, 3, 5, 7 lá một bước, xáo bằng `SecureRandom`, trừ token qua `CreditApi` trong cùng transaction; chưa có luận giải | 2026-12-03 |
