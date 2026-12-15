# Module skeleton

Cập nhật lần cuối: 2026-12-03 · Trạng thái: Đang phát triển

## Tóm tắt

Tách code thành 9 module Spring Modulith (`identity`, `content`, `reading`, `credit`, `interpretation`, `followup`, `safety`, `privacy`, `audit`) cạnh module `common` (OPEN). `credit` (ví token) thêm ở đợt token; `followup`, `safety`, `privacy` vẫn chỉ có khung.

## Thay đổi gì

- Mỗi module có `package-info.java` với `@ApplicationModule(allowedDependencies = {...})`.
- Mỗi module chỉ có package gốc và `package-info.java` (khai báo `@ApplicationModule` và các phụ thuộc cho phép); thư mục feature được tạo khi module có tính năng đầu tiên, theo `.claude/skills/project-structure/references/structure.md`. Module `identity` đã có feature (xem `identity-authentication`).
- Phụ thuộc cho phép: `safety` → `audit`, `common`; `content` → `audit`, `common` (`kbadmin` ghi audit); `identity` → `audit`, `credit`, `reading`, `common` (đăng nhập ghi hoạt động theo ngày qua `CreditApi`; hồ sơ đếm reading qua `ReadingApi`); `credit` → `common`; `reading` → `content`, `audit`, `credit`, `common`; `interpretation`, `followup` → `reading`, `content`, `audit`, `common`; `privacy` → `reading`, `followup`, `audit`, `common`; `audit` → `common`.
- `<Module>Api` ở package gốc: `content` có `ContentApi`, `audit` có `AuditApi`, `credit` có `CreditApi` (xem `card-kb`, `daily-card`, `credit-wallet`); các module còn lại chưa có.

## Vì sao

Chốt ranh giới trước khi viết nghiệp vụ để `ModularityTests` chặn phụ thuộc sai ngay từ đầu. Bản đồ module lấy từ `.claude/skills/new-module/references/architecture.md`.

## Ảnh hưởng

- API / contract: Không.
- Cấu hình / biến môi trường / cờ: Không.
- Database: Không.
- Client: Không.
- Tiền, hạn mức, state machine: Không.

## QA cần test

- `ModularityTests` pass: không có vòng phụ thuộc, không module nào vượt `allowedDependencies`.
- Thêm một import trái phép thử trên nhánh riêng và thấy `ModularityTests` đỏ.

## Rollout

Không ảnh hưởng runtime.

## Trạng thái kiểm chứng

Chưa chạy `mvn clean verify`: môi trường làm việc không tải được dependency từ Maven Central. Chỉ kiểm cú pháp bằng `javac`. Cần chạy trên máy dev.

## File chính

- `src/main/java/vn/t3tarot/api/<module>/package-info.java`
- `src/test/java/vn/t3tarot/api/ModularityTests.java`

## Liên quan

- `.claude/skills/new-module/references/architecture.md`
- [api-error-and-pagination](api-error-and-pagination.md): mã lỗi riêng của module đặt ở `<Module>/shared/enumeration`.
