# Đăng ký, đăng nhập và token

Cập nhật lần cuối: 2026-12-14 · Trạng thái: Đang phát triển

## Tóm tắt

Module `identity` cấp JWT riêng cho website và mobile: đăng ký bằng username, email và mật khẩu (bắt buộc xác minh email), đăng nhập bằng mật khẩu hoặc Google, làm mới và thu hồi refresh token, quản lý phiên. Facebook và quên mật khẩu chưa làm. Mail xác minh gửi thật qua SMTP khi `MAIL_ENABLED=true`; mặc định tắt.

## Thay đổi gì

- Cấu trúc theo feature (luật ở `.claude/skills/project-structure/references/structure.md`, mục "Cấu trúc trong module"): `identity/{register,passwordlogin,sociallogin,session,emailverification,shared}/`, mỗi feature có `controller`, `dto/request`, `dto/response`, `service` (một `<Feature>Facade` public, use case package-private), `repository`, `entity`, `enumeration`, `policy`, `client`, `config` khi cần.
- Endpoint (JSON camelCase, lỗi chỉ có mã):

  | Endpoint | Quyền | Kết quả | Mã lỗi riêng |
  | --- | --- | --- | --- |
  | `POST /auth/register` | public, cần `Idempotency-Key` | `201 {userId}` | `error.username.already_taken` (409) |
  | `POST /auth/login` | public | `200` token | `error.auth.invalid_credentials` (401), `error.auth.email_not_verified` (403), `error.rate_limit.exceeded` (429, kèm `Retry-After`) |
  | `POST /auth/social/google` | public | `200` token + `isNewUser` | `error.auth.id_token_invalid` (401), `error.auth.email_already_registered` (409) |
  | `POST /auth/refresh` | public | `200` token | `error.auth.refresh_token_invalid` (401) |
  | `POST /auth/logout` | public | `204`, luôn 204 | |
  | `POST /auth/logout-all` | access token | `204` | |
  | `GET /auth/sessions` | access token | `[{sessionId, createdAt, expiresAt, userAgent, isCurrent}]` | |
  | `DELETE /auth/sessions/{sessionId}` | access token | `204`; phiên người khác hoặc không có: `404` | |
  | `POST /auth/email/verify` | public | `204` | `error.verification_token.invalid` (400) |
  | `POST /auth/email/resend` | public, cần `Idempotency-Key` | `202`, luôn 202 | |

- Token response: `{accessToken, refreshToken, tokenType: "Bearer", expiresIn}`. Access token RS256 có `iss`, `aud`, `sub`, `exp` như bộ xác minh sẵn có, thêm claim `sid` (id phiên) và header `kid`.
- Mật khẩu: BCrypt (strength mặc định 12, cấu hình `t3tarot.identity.password-hash-strength`), tối đa 72 byte, tối thiểu 10 ký tự. Khi tên đăng nhập không tồn tại vẫn băm một mật khẩu giả để thời gian phản hồi không lộ ra điều đó.
- Khóa tài khoản: 5 lần sai (`maxFailedLogins`) khóa 30 phút (`lockoutDuration`); đang khóa vẫn trả `invalid_credentials`. Khóa hết hạn thì lần sai kế tiếp tính lại từ 1, cần đủ 5 lần sai mới khóa lại. Bộ đếm một câu SQL, giới hạn bằng `LEAST` để không tràn `smallint`. Đăng nhập đúng mật khẩu chỉ được chấp nhận khi `recordSuccess` (`UPDATE ... WHERE locked_until IS NULL OR locked_until <= :now`) cập nhật đúng 1 dòng; nếu khoá được đặt xen vào giữa lúc đọc và lúc ghi thì trả `invalid_credentials` và giữ nguyên khoá, không còn xoá khoá do request khác vừa đặt.
- Bảo vệ đăng nhập mật khẩu trước khi kiểm mật khẩu (`PasswordLoginFacade`, đều nằm ngoài transaction nên request đang chờ không giữ kết nối DB):
  - `LoginThrottle`: đếm số lần thử bằng `RateLimitCounter` (Redis, atomic), khoá Redis `rl:login:user:<SHA-256 của username đã chuẩn hoá>` (không chứa username thô) và `rl:login:ip:<ip>`. Mặc định 10 lần mỗi 60 giây cho mỗi username (tính cả lần đúng và username không tồn tại, nên không lộ tài khoản có hay không); IP mặc định tắt. Kiểm IP trước, username sau, để request bị chặn theo IP không tiêu hao hạn mức của username. Vượt giới hạn: `429 error.rate_limit.exceeded` kèm `Retry-After`.
  - `PasswordHashBulkhead`: `Semaphore` giới hạn số lần đăng nhập chạy đồng thời (mặc định bằng số CPU), đợi tối đa 1 giây rồi trả `429` với `Retry-After: 1`. Vì app chạy virtual thread nên không có giới hạn tự nhiên về số BCrypt chạy cùng lúc.
  - Cấu hình `t3tarot.identity.password-login.*` (`PasswordLoginProperties`): `rate-limit.enabled`, `max-attempts-per-username`, `username-window`, `ip-enabled`, `max-attempts-per-ip`, `ip-window`, `bulkhead.max-concurrent` (0 là số CPU), `bulkhead.acquire-timeout`.
  - Metric `login_rejected_total{reason=rate_limit_username|rate_limit_ip|bulkhead_full}`; không có nhãn chứa username hay IP.
- Giảm ghi DB khi đăng nhập: `last_login_at` (`UserIdentityHotPathRepository.recordLogin`, dùng chung với Google) chỉ ghi khi lần ghi trước đã quá `t3tarot.identity.last-login-write-interval` (mặc định 5 phút) hoặc chưa có.
- Ghi hoạt động theo ngày: `SessionIssuer.start()` (đăng nhập mật khẩu và Google) và `RefreshSession` (sau khi xoay thành công) gọi `CreditApi.recordActivity(userId)`, thêm một dòng `user_daily_activity` cho ngày Việt Nam hiện tại (`ON CONFLICT DO NOTHING`); xem [credit-wallet](credit-wallet.md).
- Thu hồi access token: mỗi lần thu hồi phiên, `SessionFacade` (sau khi transaction của use case đã commit) ghi `rv:sid:<sessionId>` vào Redis qua `AccessTokenRevocationStore` (`common/security/jwt`), hạn bằng `accessTokenTtl`; `AccessTokenRevocationValidator` trong `JwtDecoderConfig` đọc claim `sid` ở mỗi request và từ chối nếu có khoá. `revokeByHash` và `revokeAllOfUser` dùng `UPDATE ... RETURNING id` (vẫn một câu SQL) để biết đúng các phiên vừa bị thu hồi; `DELETE /auth/sessions/{sessionId}` chỉ ghi denylist khi `revokeOfUser` thật sự thu hồi (phiên của người khác trả `404`, không ghi). Token thiếu `sid` hoặc `sid` không phải UUID không bị chặn. Redis lỗi lúc ghi: thu hồi ở DB vẫn thành công, ghi log `warn` (chỉ `errorType`) và tăng `access_token_revocation_redis_error_total{operation="write"}`; Redis lỗi lúc kiểm: cho qua, `operation="check"`. Chưa đưa việc phát hiện refresh token bị dùng lại (`revokeByPreviousHash`) vào denylist: phiên bị thu hồi ở DB nhưng access token đang sống vẫn dùng được đến khi hết hạn.
- Refresh token: 32 byte `SecureRandom`, chỉ lưu SHA-256. Xoay bằng một câu `UPDATE ... WHERE` (compare-and-set). Dùng lại token cũ trong cửa sổ ân hạn (mặc định 10 giây tính từ lần xoay đầu) thì cấp cặp mới và giữ nguyên mốc ân hạn; quá cửa sổ thì thu hồi cả phiên. Phiên hết hạn tuyệt đối 30 ngày từ lúc đăng nhập (không kéo dài khi refresh).
- Google: xác minh chữ ký qua JWKS của Google (timeout 2 giây kết nối, 3 giây đọc), kiểm `iss`, `aud` (danh sách `GOOGLE_CLIENT_IDS`), `exp`, `email_verified`. Không tự gộp với tài khoản mật khẩu cùng email: trả `email_already_registered`. JWKS không tới được: `503 error.server.unavailable`.
- Xác minh email: token 32 byte, chỉ lưu hash, hạn 24 giờ, dùng một lần; gửi lại tối đa một lần mỗi 60 giây. Gửi mail qua `VerificationMailSender` (`emailverification/client`): `SmtpVerificationMailSender` (gửi thật, template HTML `templates/mail/email-verification.html`) khi `t3tarot.verification-mail.enabled` (`MAIL_ENABLED=true`), chạy bất đồng bộ qua `VerificationMailDispatcher` (`MAIL_ASYNC_*`); mặc định `MAIL_ENABLED=false` dùng `LoggingVerificationMailSender`, chỉ ghi log cảnh báo và không gửi. Link trong mail trỏ tới trang HTML `GET /auth/email/verify-page?token=...` (`EmailVerificationPageController`, công khai, ẩn khỏi Swagger, không áp CORS): `GET` hiển thị nút xác nhận, `POST` mới xác minh và trả trang kết quả; xem `docs/api/endpoints.md`.
- Email trùng khi đăng ký trả `201` như bình thường và không tạo gì, để không lộ email đã có tài khoản.
- `common`: `RsaPrivateKeys`, `PemKeySource`, `UuidV7Generator`, `AccessTokenClaims.SESSION_ID`, `AccessTokenAuthentication.sessionId()` và `user()`.
- Log để truy vết (SLF4J, `requestId` có sẵn trong MDC): `common/web/AccessLoggingFilter` ghi `METHOD path status thời-gian` cho mọi request (không ghi query, header, body); mỗi `Facade` ghi một dòng `info` khi thành công, ví dụ `register userId=...`, `session.revoke userId=... sessionId=...`, `login.google isNewUser=...`. Không log email, username, mật khẩu, token. Mẫu log console đổi sang `logging.pattern.console` có giờ, `requestId`, tên logger.

## Vì sao

- Facade theo feature để controller và feature khác chỉ có một cửa vào; đọc một tính năng chỉ cần mở một thư mục.
- Cửa sổ ân hạn neo vào lần xoay đầu vì app mất mạng sẽ gửi lại cùng token nhiều lần; nếu mỗi lần dùng lại làm trượt cửa sổ thì lần thứ ba bị đăng xuất.
- Toàn bộ `identity` dùng `JdbcClient`: mọi bảng ở đây nằm trên đường compare-and-set hoặc ràng buộc UNIQUE. Giả định: không cần Hibernate cho module này.
- Miễn `Idempotency-Key` cho login, refresh, logout, verify (tự idempotent hoặc đã bị ràng buộc bởi credential); `register` và `resend` chỉ kiểm key hợp lệ. Giả định: chống trùng bằng UNIQUE là đủ cho MVP.
- `recordSuccess` ghi một dòng `password_credential` mỗi lần đăng nhập đúng, kể cả khi bộ đếm đang sạch, vì quyết định "khoá có đang hiệu lực không" phải nằm trong chính câu ghi (đọc từ số dòng cập nhật). Giả định: cập nhật theo khoá chính, không đụng cột có index nên rẻ; chưa đo. Câu này một mình không chặn được kẻ tấn công bắn song song nhiều lần đoán trước khi bộ đếm kịp tăng; phần đó do cổng đếm Redis `LoginThrottle` giới hạn (tối đa 10 lần đoán mỗi username mỗi 60 giây, thay vì không giới hạn), nên số lần đoán trước khi khoá DB có hiệu lực vẫn có thể vượt 5 nhưng bị chặn ở 10.
- Cổng đếm Redis trước BCrypt (thay vì chỉ khoá ở DB) vì BCrypt là nút thắt CPU, và `LoginWithPassword` chạy trong một transaction đã chạm DB trước khi băm nên giữ một kết nối suốt lúc băm (pool mặc định 10; suy ra từ code, chưa đo). Mặc định IP tắt: `ClientInfoResolver` dùng `request.getRemoteAddr()` và chưa cấu hình `server.forward-headers-strategy`, nên sau ingress mọi request mang cùng một IP và giới hạn theo IP sẽ chặn cả site. Chỉ bật `LOGIN_RATE_LIMIT_IP_ENABLED` sau khi ingress cấu hình header chuyển tiếp đáng tin. Đánh đổi chấp nhận: kẻ tấn công có thể dùng hết hạn mức của một username để làm chậm đăng nhập của chủ tài khoản đó tối đa 60 giây (đã có sẵn với khoá 15 phút ở DB).
- `last_login_at` chỉ được ghi vào, chưa có chỗ nào trong code đọc ra, nên làm tròn theo 5 phút không ảnh hưởng chức năng hiện có. Giả định: chưa có báo cáo hay audit nào cần mốc đăng nhập chính xác từng lần.
- Đã chốt với chủ dự án: chặn đăng nhập đến khi xác minh email; chỉ Google trước; xoay refresh token có phát hiện dùng lại.

## Ảnh hưởng

- API / contract: 10 endpoint mới ở trên; app cũ chưa dùng nên không phá tương thích. Sau `POST /auth/logout`, `POST /auth/logout-all` và `DELETE /auth/sessions/{sessionId}`, access token của phiên bị thu hồi bị từ chối ngay (`401 error.auth.unauthenticated`); contract không đổi (vẫn `204`, không mã lỗi mới). Ngoại lệ: khi Redis lỗi lúc kiểm tra thì cho qua, access token chỉ hết hiệu lực khi tự hết hạn (15 phút); cờ `JWT_ACCESS_TOKEN_REVOCATION_ENABLED=false` đưa về hành vi cũ (dùng được đến hết hạn). `POST /auth/login` có thêm `429 error.rate_limit.exceeded` với header `Retry-After`; app chưa phát hành nên chưa phá tương thích, nhưng website và app cần xử lý mã này (chờ đúng số giây rồi mới thử lại).
- Cấu hình / biến môi trường mới: `LOGIN_RATE_LIMIT_ENABLED`, `LOGIN_RATE_LIMIT_USERNAME_MAX`, `LOGIN_RATE_LIMIT_USERNAME_WINDOW`, `LOGIN_RATE_LIMIT_IP_ENABLED`, `LOGIN_RATE_LIMIT_IP_MAX`, `LOGIN_RATE_LIMIT_IP_WINDOW`, `LOGIN_HASH_MAX_CONCURRENT`, `LOGIN_HASH_ACQUIRE_TIMEOUT`, `AUTH_LAST_LOGIN_WRITE_INTERVAL` (đã thêm vào `.env.example`). `JWT_ACCESS_TOKEN_REVOCATION_ENABLED` (mặc định `true`, trong `.env.example`) bật hoặc tắt denylist access token; mỗi request có token mang `sid` thêm một lệnh Redis `EXISTS`, nên Redis chậm sẽ cộng thêm độ trễ (timeout Redis mặc định 100 ms). Đăng nhập giờ phụ thuộc Redis (đã có sẵn trong compose); Redis lỗi thì dùng bộ đếm trong bộ nhớ từng pod.
- Cấu hình / biến môi trường: `JWT_PRIVATE_KEY` (chuỗi khoá) hoặc `JWT_PRIVATE_KEY_LOCATION` (đường dẫn file PEM, ví dụ `file:./secrets/jwt-private.pem`): PKCS#8, bắt buộc đúng một trong hai, phải khớp khoá công khai, kiểm lúc khởi động, `JWT_KEY_ID`, `JWT_ACCESS_TTL`, `JWT_REFRESH_TTL`, `AUTH_REFRESH_GRACE`, `GOOGLE_CLIENT_IDS`. `t3tarot.security.public-paths` có thêm 8 đường dẫn công khai (đăng ký, đăng nhập, social, refresh, logout, verify, verify-page, resend) vì người dùng chưa có token khi gọi. Biến gửi mail: `MAIL_ENABLED`, `MAIL_HOST`, `MAIL_PORT`, `MAIL_USERNAME`, `MAIL_PASSWORD`, `MAIL_FROM`, `MAIL_FROM_NAME`, `MAIL_ASYNC_*`, `APP_PUBLIC_BASE_URL`, `APP_WEB_BASE_URL`, `APP_WEB_LOGIN_PATH`, `APP_WEB_RESEND_PATH`, `APP_WEB_HOME_PATH` (đều có trong `.env.example`).
- Database: migration `V2__add_refresh_rotation_and_email_verification.sql` (hai cột trên `auth_session`, bảng `email_verification`). Bảng tài khoản nằm ở `V1`.
- Client: website và mobile dùng chung hợp đồng; app lưu refresh token ở nơi an toàn, gọi refresh một luồng duy nhất.
- Tiền, hạn mức, state machine: Không.

## QA cần test

- Đăng ký (trùng username không phân biệt hoa thường, trùng email, mật khẩu quá 72 byte, thiếu `Idempotency-Key`), xác minh (hết hạn, dùng lại), đăng nhập (sai mật khẩu, chưa xác minh, khóa, hết khóa), refresh (cửa sổ ân hạn, dùng lại sau cửa sổ, phiên hết hạn), logout, logout-all, IDOR khi thu hồi phiên, Google (sai audience, hết hạn, email chưa xác minh, trùng email mật khẩu).
- Refresh song song cùng một token (xem `RefreshSessionConcurrencyTest`).
- Đăng nhập đúng mật khẩu song song với lần sai thứ năm: khoá không bị xoá (xem `PasswordCredentialHotPathRepositoryTest`).
- Giới hạn tốc độ đăng nhập: lần thứ 11 trong 60 giây cho cùng username (kể cả viết hoa, thừa khoảng trắng, username không tồn tại, mật khẩu đúng) trả `429` kèm `Retry-After`; username khác không bị ảnh hưởng; body không có câu chữ. Redis tắt giữa chừng: vẫn bị chặn ở mức từng pod (xem `RateLimitCounterTest`). Bulkhead đầy: `429` với `Retry-After: 1` (xem `PasswordHashBulkheadTest`).
- Hạ tầng thật: thử tay với ingress để xác nhận `request.getRemoteAddr()` là IP ngoài hay IP ingress trước khi bật giới hạn theo IP.
- Chưa kiểm với Google thật (chỉ khóa giả); cần thử tay một lần với client ID thật.

## Rollout

Cấp khóa riêng và khóa công khai trước khi triển khai (cùng cặp), đặt `GOOGLE_CLIENT_IDS` cho web, iOS, Android. Đăng ký bằng mật khẩu chỉ dùng được ngoài môi trường test khi đặt `MAIL_ENABLED=true` cùng thông tin SMTP (nếu không, không có mail xác minh nào được gửi). Giới hạn đăng nhập bật sẵn theo username; để bật theo IP cần ingress đặt header chuyển tiếp đáng tin và `server.forward-headers-strategy` rồi đặt `LOGIN_RATE_LIMIT_IP_ENABLED=true`. Lùi giới hạn đăng nhập: đặt `LOGIN_RATE_LIMIT_ENABLED=false` (không cần deploy lại code). Lùi: gỡ các đường dẫn khỏi `public-paths`; migration V2 chỉ thêm cột và bảng nên không cần lùi dữ liệu.

## Trạng thái kiểm chứng

`mvn clean verify` (cần Docker): toàn bộ test xanh, gồm `ModularityTests` và test tích hợp Testcontainers PostgreSQL 17 cho từng controller và khóa/xoay token. Coverage dòng của service, controller, client, config và util `common` thuộc task đều ≥ 80% (đo bằng JaCoCo `jacoco.csv`). Sau thay đổi `recordSuccess`, giới hạn đăng nhập, bulkhead và giảm ghi `last_login_at` (2026-11-21): `mvn clean verify` chạy 483 test, 0 lỗi, 0 bỏ qua, BUILD SUCCESS. Coverage dòng (JaCoCo): `LocalWindowCounter`, `RateLimitCounter`, `RateLimitedException`, `LoginThrottle`, `PasswordHashBulkhead`, `PasswordLoginFacade`, `UserIdentityHotPathRepository`, `PasswordCredentialHotPathRepository` đều 100%; `GlobalExceptionHandler` 97,9%; `LoginWithPassword` 96,8%. Nhánh `recordSuccess` trả `false` trong `LoginWithPassword` chỉ được kiểm gián tiếp ở tầng repository vì không dựng được cuộc đua đúng thời điểm ở tầng controller. Chưa kiểm: Swagger bằng UI (`SWAGGER_ENABLED`), tải thật (chưa đo số login/giây và độ trễ BCrypt), bulkhead và limiter trên cụm nhiều pod. Chưa chạy: Google thật, hạ tầng Kubernetes. Phần log (`AccessLoggingFilter`, log ở các Facade) chưa có test theo yêu cầu của chủ dự án (2026-11-21), nên chưa đạt ngưỡng coverage 80% cho `AccessLoggingFilter`.

## File chính

- `src/main/java/vn/t3tarot/api/identity/`
- `src/main/resources/db/migration/V2__add_refresh_rotation_and_email_verification.sql`
- `src/main/java/vn/t3tarot/api/common/security/jwt/RsaPrivateKeys.java`, `.../common/random/UuidV7Generator.java`
- `src/test/java/vn/t3tarot/api/identity/`

## Liên quan

- [security-access-control](security-access-control.md): bộ xác minh JWT, `public-paths`.
- [api-error-and-pagination](api-error-and-pagination.md): mã lỗi và `Idempotency-Key`.
- `docs/T3Tarot — Thiết kế dữ liệu_ ERD, UML & bảng PostgreSQL.md`: bảng tài khoản.
