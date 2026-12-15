# Danh sách endpoint

Cập nhật lần cuối: 2026-12-15 · Tổng: 31 endpoint JSON (cộng một trang HTML xác minh email không tính vào thống kê)

Tài liệu đọc nhanh mọi endpoint đang có trong code, dùng để thống kê và tra cứu khi chưa mở được Swagger UI. Nguồn sự thật vẫn là code và Swagger (`/swagger-ui/index.html`, `/v3/api-docs` khi `SWAGGER_ENABLED=true`). Workflow `create-endpoint` và `modify-endpoint` cập nhật file này mỗi lần thêm hoặc sửa endpoint; quy tắc ghi ở cuối file. Happy case: collection Bruno ở `bruno/` (mở bằng Open Collection, xem [bruno/README.md](../../bruno/README.md)), curl ở `curl/` ([curl/README.md](../../curl/README.md)).

## Thống kê

| Module | Feature | Số endpoint | Công khai | Access token (USER) | Cần `ROLE_ADMIN` |
| --- | --- | --- | --- | --- | --- |
| identity | register | 1 | 1 | 0 | 0 |
| identity | passwordlogin | 1 | 1 | 0 | 0 |
| identity | sociallogin | 1 | 1 | 0 | 0 |
| identity | session | 5 | 2 | 3 | 0 |
| identity | emailverification | 2 | 2 | 0 | 0 |
| identity | profile | 3 | 0 | 3 | 0 |
| reading | dailycard | 1 | 0 | 1 | 0 |
| reading | history | 2 | 0 | 2 | 0 |
| reading | spread | 1 | 0 | 1 | 0 |
| reading | stats | 1 | 0 | 1 | 0 |
| credit | wallet | 1 | 0 | 1 | 0 |
| credit | ledger | 1 | 0 | 1 | 0 |
| content | kbadmin | 9 | 0 | 0 | 9 |
| interpretation | providerconfig | 2 | 0 | 0 | 2 |
| **Tổng** | | **31** | **7** | **13** | **11** |

## Bảng tổng hợp

| # | Method | Path | Module / feature | Quyền | `Idempotency-Key` | Client | Thành công | Thêm ngày | Trạng thái | Curl |
| --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- |
| 1 | POST | `/auth/register` | identity / register | Công khai | Bắt buộc | Website, iOS, Android | 201 | 2026-11-19 | Đang phát triển | [01-register](../../curl/identity/01-register.curl) |
| 2 | POST | `/auth/login` | identity / passwordlogin | Công khai | Không | Website, iOS, Android | 200 | 2026-11-19 | Đang phát triển | [02-login](../../curl/identity/02-login.curl) |
| 3 | POST | `/auth/social/google` | identity / sociallogin | Công khai | Không | Website, iOS, Android | 200 | 2026-11-19 | Đang phát triển | [03-social-google](../../curl/identity/03-social-google.curl) |
| 4 | POST | `/auth/refresh` | identity / session | Công khai | Không | Website, iOS, Android | 200 | 2026-11-19 | Đang phát triển | [04-refresh](../../curl/identity/04-refresh.curl) |
| 5 | POST | `/auth/logout` | identity / session | Công khai | Không | Website, iOS, Android | 204 | 2026-12-14 | Đang phát triển | [05-logout](../../curl/identity/05-logout.curl) |
| 6 | POST | `/auth/logout-all` | identity / session | Access token | Không | Website, iOS, Android | 204 | 2026-12-14 | Đang phát triển | [06-logout-all](../../curl/identity/06-logout-all.curl) |
| 7 | GET | `/auth/sessions` | identity / session | Access token | Không | Website, iOS, Android | 200 | 2026-11-19 | Đang phát triển | [07-sessions-list](../../curl/identity/07-sessions-list.curl) |
| 8 | DELETE | `/auth/sessions/{sessionId}` | identity / session | Access token | Không | Website, iOS, Android | 204 | 2026-12-14 | Đang phát triển | [08-session-revoke](../../curl/identity/08-session-revoke.curl) |
| 9 | POST | `/auth/email/verify` | identity / emailverification | Công khai | Không | Website, iOS, Android | 204 | 2026-11-19 | Đang phát triển | [09-email-verify](../../curl/identity/09-email-verify.curl) |
| 10 | POST | `/auth/email/resend` | identity / emailverification | Công khai | Bắt buộc | Website, iOS, Android | 202 | 2026-11-19 | Đang phát triển | [10-email-resend](../../curl/identity/10-email-resend.curl) |
| 11 | POST | `/readings/daily` | reading / dailycard | Access token | Bắt buộc | Website, iOS, Android | 201 (bốc mới), 200 (đã có) | 2026-11-21 | Đang phát triển | [11-daily-card](../../curl/reading/11-daily-card.curl) |
| 12 | GET | `/readings` | reading / history | Access token | Không | Website, iOS, Android | 200 | 2026-11-21 | Đang phát triển | [12-reading-history](../../curl/reading/12-reading-history.curl) |
| 13 | GET | `/readings/{readingId}` | reading / history | Access token | Không | Website, iOS, Android | 200 | 2026-11-21 | Đang phát triển | [13-reading-view](../../curl/reading/13-reading-view.curl) |
| 14 | GET | `/credits/wallet` | credit / wallet | Access token | Không | Website, iOS, Android | 200 | 2026-12-03 | Đang phát triển | [14-credit-wallet](../../curl/credit/14-credit-wallet.curl) |
| 15 | GET | `/credits/ledger` | credit / ledger | Access token | Không | Website, iOS, Android | 200 | 2026-12-03 | Đang phát triển | [15-credit-ledger](../../curl/credit/15-credit-ledger.curl) |
| 16 | POST | `/readings` | reading / spread | Access token | Bắt buộc | Website, iOS, Android | 201 (tạo mới), 200 (gửi lại cùng key) | 2026-12-03 | Đang phát triển | [16-spread-reading](../../curl/reading/16-spread-reading.curl) |
| 17 | GET | `/admin/llm-providers` | interpretation / providerconfig | `ROLE_ADMIN` | Không | Website (trang quản trị) | 200 | 2026-12-03 | Đang phát triển | [17-llm-providers-list](../../curl/interpretation/17-llm-providers-list.curl) |
| 18 | PUT | `/admin/llm-providers/{code}` | interpretation / providerconfig | `ROLE_ADMIN` | Bắt buộc | Website (trang quản trị) | 200 | 2026-12-03 | Đang phát triển | [18-llm-provider-update](../../curl/interpretation/18-llm-provider-update.curl) |
| 19 | GET | `/admin/content/versions` | content / kbadmin | `ROLE_ADMIN` | Không | Website (trang quản trị) | 200 | 2026-12-03 | Đang phát triển | [19-kb-versions-list](../../curl/content/19-kb-versions-list.curl) |
| 20 | GET | `/admin/content/versions/{versionId}/coverage` | content / kbadmin | `ROLE_ADMIN` | Không | Website (trang quản trị) | 200 | 2026-12-03 | Đang phát triển | [20-kb-version-coverage](../../curl/content/20-kb-version-coverage.curl) |
| 21 | POST | `/admin/content/versions/{versionId}/activate` | content / kbadmin | `ROLE_ADMIN` | Bắt buộc | Website (trang quản trị) | 200 | 2026-12-03 | Đang phát triển | [21-kb-version-activate](../../curl/content/21-kb-version-activate.curl) |
| 22 | GET | `/admin/content/versions/{versionId}/meanings` | content / kbadmin | `ROLE_ADMIN` | Không | Website (trang quản trị) | 200 | 2026-12-03 | Đang phát triển | [22-kb-meanings-list](../../curl/content/22-kb-meanings-list.curl) |
| 23 | GET | `/admin/content/versions/{versionId}/meanings/{meaningId}` | content / kbadmin | `ROLE_ADMIN` | Không | Website (trang quản trị) | 200 | 2026-12-03 | Đang phát triển | [23-kb-meaning-view](../../curl/content/23-kb-meaning-view.curl) |
| 24 | POST | `/admin/content/versions/{versionId}/meanings/{meaningId}/approve` | content / kbadmin | `ROLE_ADMIN` | Bắt buộc | Website (trang quản trị) | 200 | 2026-12-03 | Đang phát triển | [24-kb-meaning-approve](../../curl/content/24-kb-meaning-approve.curl) |
| 25 | POST | `/admin/content/versions/{versionId}/meanings/{meaningId}/publish` | content / kbadmin | `ROLE_ADMIN` | Bắt buộc | Website (trang quản trị) | 200 | 2026-12-03 | Đang phát triển | [25-kb-meaning-publish](../../curl/content/25-kb-meaning-publish.curl) |
| 26 | POST | `/admin/content/versions/{versionId}/meanings/bulk-approve` | content / kbadmin | `ROLE_ADMIN` | Bắt buộc | Website (trang quản trị) | 200 | 2026-12-03 | Đang phát triển | [26-kb-meanings-bulk-approve](../../curl/content/26-kb-meanings-bulk-approve.curl) |
| 27 | POST | `/admin/content/versions/{versionId}/meanings/bulk-publish` | content / kbadmin | `ROLE_ADMIN` | Bắt buộc | Website (trang quản trị) | 200 | 2026-12-03 | Đang phát triển | [27-kb-meanings-bulk-publish](../../curl/content/27-kb-meanings-bulk-publish.curl) |
| 28 | GET | `/users/me` | identity / profile | Access token | Không | Website, iOS, Android | 200 | 2026-12-15 | Đang phát triển | [28-profile-view](../../curl/identity/28-profile-view.curl) |
| 29 | PATCH | `/users/me` | identity / profile | Access token | Bắt buộc (không lưu) | Website, iOS, Android | 200 | 2026-12-15 | Đang phát triển | [29-profile-update](../../curl/identity/29-profile-update.curl) |
| 30 | GET | `/users/me/stats` | reading / stats | Access token | Không | Website, iOS, Android | 200 | 2026-12-14 | Đang phát triển | [30-user-stats](../../curl/reading/30-user-stats.curl) |
| 31 | GET | `/users/me/avatars` | identity / profile | Access token | Không | Website, iOS, Android | 200 | 2026-12-15 | Đang phát triển | [31-profile-avatars](../../curl/identity/31-profile-avatars.curl) |

Client: endpoint 1 đến 16 và 28 đến 30 dùng chung cho website, iOS và Android (theo changelog `identity-authentication`, `credit-wallet`, `spread-reading`, `identity-profile`, `reading-stats`); chưa có app phát hành nên chưa có phiên bản app tối thiểu. Endpoint 17 đến 27 (`/admin/**`) chỉ trang quản trị trên website gọi, app mobile không gọi. Mọi `/admin/**` cần access token có claim `roles` chứa `ADMIN` (`ROLE_ADMIN`): không token trả `401`, token `USER` trả `403 error.auth.forbidden`. Claim `roles` đổi khi cấp token mới (tối đa 15 phút, hoặc ngay lúc refresh).

Số thứ tự trùng tên file Bruno và curl: `bruno/<module>/<NN>-<tên>.bru`, `curl/<module>/<NN>-<tên>.curl`.

## Quy ước chung

- JSON camelCase; thời điểm theo ISO-8601 UTC (`Instant`).
- Endpoint cần token: header `Authorization: Bearer <accessToken>`. `userId` lấy từ token, không gửi trong body, query hay path.
- `Idempotency-Key`: UUID. Thiếu thì `400 error.idempotency_key.is_missing`, sai định dạng thì `400 error.idempotency_key.is_invalid`.
- Body lỗi chỉ có mã, không có câu chữ: `{status, code, requestId, errors?: [{field, code}]}`. Chi tiết ở `docs/changelog/api-error-and-pagination.md`.
- Lỗi chung mọi endpoint có thể trả:

  | HTTP | Mã | Khi nào |
  | --- | --- | --- |
  | 400 | `error.invalid_request.malformed` | Body không phải JSON hợp lệ |
  | 400 | `error.invalid_param.is_invalid` | Vi phạm validate; chi tiết từng field trong `errors` (`error.invalid_param.is_missing`, `length_out_of_range`, `invalid_format`, `out_of_range`, `invalid_type`) |
  | 401 | `error.auth.unauthenticated` | Endpoint cần token mà thiếu, hết hạn, sai token hoặc thuộc phiên đã bị thu hồi (logout, logout-all, thu hồi phiên; xem endpoint 5, 6, 8) |
  | 405 | `error.http.method_not_allowed` | Sai method |
  | 415 | `error.http.unsupported_media_type` | Không gửi `Content-Type: application/json` |
  | 500 | `error.server.internal` | Lỗi không lường trước |

- Token response dùng chung (endpoint 2, 4): `{accessToken: string, refreshToken: string, tokenType: "Bearer", expiresIn: number}`. `expiresIn` tính bằng giây (mặc định 900).

## Chi tiết

### 1. POST `/auth/register`

Đăng ký bằng username, email, mật khẩu. Tài khoản phải xác minh email trước khi đăng nhập.

| Header | Bắt buộc | Ghi chú |
| --- | --- | --- |
| `Idempotency-Key` | Có | UUID |

| Field body | Kiểu | Bắt buộc | Ràng buộc |
| --- | --- | --- | --- |
| `username` | string | Có | `^[A-Za-z0-9_.]{3,32}$`; không phân biệt hoa thường khi kiểm trùng |
| `email` | string | Có | Email hợp lệ, tối đa 320 ký tự |
| `password` | string | Có | Tối thiểu 10 ký tự, tối đa 72 byte |

Thành công `201`: `{userId: uuid}`. Email đã có tài khoản vẫn trả `201` và không tạo gì (không lộ email đã đăng ký).

| HTTP | Mã lỗi riêng |
| --- | --- |
| 409 | `error.username.already_taken` |

### 2. POST `/auth/login`

Đăng nhập bằng username và mật khẩu.

| Field body | Kiểu | Bắt buộc | Ràng buộc |
| --- | --- | --- | --- |
| `username` | string | Có | Tối đa 32 ký tự |
| `password` | string | Có | Tối đa 72 byte |

Thành công `200`: token response. Sai 5 lần liên tiếp thì khoá 30 phút; khi đang khoá vẫn trả `invalid_credentials`; khoá hết hạn thì lần sai kế tiếp tính lại từ 1. Trước khi kiểm mật khẩu, server giới hạn số lần thử theo username (mặc định 10 lần mỗi 60 giây, không phân biệt hoa thường; tính cả username không tồn tại) và theo IP khi bật (mặc định tắt); giới hạn số lượt băm mật khẩu chạy đồng thời. Vượt giới hạn trả `429` kèm header `Retry-After` (giây); client nên chờ rồi thử lại, không thử lại ngay.

| HTTP | Mã lỗi riêng |
| --- | --- |
| 401 | `error.auth.invalid_credentials` |
| 403 | `error.auth.email_not_verified` |
| 429 | `error.rate_limit.exceeded` (kèm `Retry-After`) |

### 3. POST `/auth/social/google`

Đăng nhập bằng ID token Google mà client lấy được. Server kiểm chữ ký, `iss`, `aud`, `exp`, `email_verified`.

| Field body | Kiểu | Bắt buộc | Ràng buộc |
| --- | --- | --- | --- |
| `idToken` | string | Có | Tối đa 4096 ký tự |

Thành công `200`: token response thêm `isNewUser: boolean`.

| HTTP | Mã lỗi riêng |
| --- | --- |
| 401 | `error.auth.id_token_invalid` |
| 409 | `error.auth.email_already_registered` (email đã dùng cho tài khoản mật khẩu) |
| 503 | `error.server.unavailable` (không tới được JWKS của Google) |

### 4. POST `/auth/refresh`

Đổi refresh token lấy cặp token mới; refresh token cũ bị xoay. Gửi lại token cũ trong 10 giây sau lần xoay đầu vẫn được cấp cặp mới; quá thời gian đó thì thu hồi cả phiên.

| Field body | Kiểu | Bắt buộc | Ràng buộc |
| --- | --- | --- | --- |
| `refreshToken` | string | Có | Tối đa 128 ký tự |

Thành công `200`: token response.

| HTTP | Mã lỗi riêng |
| --- | --- |
| 401 | `error.auth.refresh_token_invalid` |

### 5. POST `/auth/logout`

Thu hồi phiên của refresh token. Luôn trả `204`, kể cả token không tồn tại.

| Field body | Kiểu | Bắt buộc | Ràng buộc |
| --- | --- | --- | --- |
| `refreshToken` | string | Có | Tối đa 128 ký tự |

Thành công `204`, không body. Không có mã lỗi riêng. Access token của các phiên bị thu hồi bị từ chối ngay (`401 error.auth.unauthenticated`) nhờ denylist Redis theo `sid` (khoá `rv:sid:<sessionId>`, hạn bằng thời hạn access token). Ngoại lệ: Redis lỗi lúc kiểm thì cho qua (fail-open), nên khi đó access token chỉ hết hiệu lực khi tự hết hạn (tối đa 15 phút); Redis lỗi lúc ghi thì thu hồi ở DB vẫn thành công và `204` vẫn trả như thường. Tắt bằng `JWT_ACCESS_TOKEN_REVOCATION_ENABLED=false` (khi đó access token dùng được đến khi hết hạn).

### 6. POST `/auth/logout-all`

Thu hồi mọi phiên của người gọi. Không body.

Thành công `204`. Không có mã lỗi riêng. Access token của các phiên bị thu hồi bị từ chối ngay (`401 error.auth.unauthenticated`) nhờ denylist Redis theo `sid` (khoá `rv:sid:<sessionId>`, hạn bằng thời hạn access token). Ngoại lệ: Redis lỗi lúc kiểm thì cho qua (fail-open), nên khi đó access token chỉ hết hiệu lực khi tự hết hạn (tối đa 15 phút); Redis lỗi lúc ghi thì thu hồi ở DB vẫn thành công và `204` vẫn trả như thường. Tắt bằng `JWT_ACCESS_TOKEN_REVOCATION_ENABLED=false` (khi đó access token dùng được đến khi hết hạn). Gọi lại endpoint cần token bằng access token của chính phiên vừa thu hồi trả `401`.

### 7. GET `/auth/sessions`

Liệt kê phiên đang hoạt động của người gọi.

Thành công `200`: mảng `[{sessionId: uuid, createdAt: instant, expiresAt: instant, userAgent: string, isCurrent: boolean}]`. `isCurrent` là phiên của access token đang gọi.

### 8. DELETE `/auth/sessions/{sessionId}`

Thu hồi một phiên của người gọi.

| Path | Kiểu | Ghi chú |
| --- | --- | --- |
| `sessionId` | uuid | Sai định dạng: `400` với `error.invalid_param.invalid_type` |

Thành công `204`. Chỉ khi phiên của người gọi thật sự bị thu hồi ở lần gọi này thì access token của phiên đó mới bị đưa vào denylist (phiên của người khác không bao giờ bị ghi). Access token của các phiên bị thu hồi bị từ chối ngay (`401 error.auth.unauthenticated`) nhờ denylist Redis theo `sid` (khoá `rv:sid:<sessionId>`, hạn bằng thời hạn access token). Ngoại lệ: Redis lỗi lúc kiểm thì cho qua (fail-open), nên khi đó access token chỉ hết hiệu lực khi tự hết hạn (tối đa 15 phút); Redis lỗi lúc ghi thì thu hồi ở DB vẫn thành công và `204` vẫn trả như thường. Tắt bằng `JWT_ACCESS_TOKEN_REVOCATION_ENABLED=false` (khi đó access token dùng được đến khi hết hạn).

| HTTP | Mã lỗi riêng |
| --- | --- |
| 404 | `error.resource.not_found` (phiên không tồn tại hoặc của người khác) |

### 9. POST `/auth/email/verify`

Xác minh email bằng token trong mail (dạng JSON, cho client tự gọi). Token hạn 24 giờ, dùng một lần. Link trong mail thật trỏ tới trang HTML `/auth/email/verify-page` (xem mục "Trang HTML xác minh email" ở cuối phần chi tiết), không trỏ tới endpoint này.

| Field body | Kiểu | Bắt buộc | Ràng buộc |
| --- | --- | --- | --- |
| `token` | string | Có | Tối đa 128 ký tự |

Thành công `204`.

| HTTP | Mã lỗi riêng |
| --- | --- |
| 400 | `error.verification_token.invalid` (sai, hết hạn hoặc đã dùng) |

### 10. POST `/auth/email/resend`

Gửi lại mail xác minh nếu email đã đăng ký và chưa xác minh; tối đa một lần mỗi 60 giây. Luôn trả `202` để không lộ email có tồn tại hay không. Khi `MAIL_ENABLED=true` server gửi mail thật qua SMTP (`MAIL_HOST`, `MAIL_PORT`, `MAIL_USERNAME`, `MAIL_PASSWORD`, `MAIL_FROM`), bất đồng bộ qua hàng đợi `MAIL_ASYNC_*` nên `202` không bảo đảm mail đã tới hộp thư. Khi `MAIL_ENABLED=false` (mặc định) không gửi gì, chỉ ghi một dòng log cảnh báo (`verification_mail_not_delivered`).

| Header | Bắt buộc | Ghi chú |
| --- | --- | --- |
| `Idempotency-Key` | Có | UUID |

| Field body | Kiểu | Bắt buộc | Ràng buộc |
| --- | --- | --- | --- |
| `email` | string | Có | Email hợp lệ, tối đa 320 ký tự |

Thành công `202`. Không có mã lỗi riêng.

### 11. POST `/readings/daily`

Lấy hoặc bốc lá daily của người gọi cho hôm nay. Ngày do server quyết định theo `Asia/Ho_Chi_Minh` (cut-off 00:00); giờ và múi giờ client bị bỏ qua. Lần gọi đầu trong ngày bốc lá bằng `SecureRandom`, lưu rồi trả `201`; mọi lần sau trong ngày (gửi lại, gọi đồng thời) trả `200` đúng lá đó. Miễn phí: không trừ token, không đụng ví. Không có API bốc lại. Áp `reversal_mode` của người dùng tại lúc bốc (`OFF`: luôn xuôi; `BLOCKED`: mỗi lá 50% ngược) và lưu snapshot vào reading. Không body. Chưa gọi LLM, chưa có luận giải.

| Header | Bắt buộc | Ghi chú |
| --- | --- | --- |
| `Idempotency-Key` | Có | UUID. Chống trùng thật sự dựa trên unique `(user_id, draw_date)`; key được lưu ở `reading.idempotency_key`, nên dùng lại cùng key cho một ngày khác bị từ chối |

Thành công `201` hoặc `200`: `{readingId: uuid, drawDate: date, status: string, card: {id: number, code: string, isReversed: boolean}}`. `status` của lá mới là `DRAWN`; lần gọi sau trả trạng thái hiện hành của reading. `card.id` từ 0 đến 77.

| HTTP | Mã lỗi riêng |
| --- | --- |
| 400 | `error.idempotency_key.is_missing`, `error.idempotency_key.is_invalid` |
| 403 | `error.auth.forbidden` (tài khoản không `ACTIVE`) |
| 422 | `error.idempotency_key.is_reused` (key đã dùng cho ngày khác), `error.daily_card.reversal_mode_unsupported` (chế độ lá ngược của người dùng là `OPPOSITE`) |
| 503 | `error.daily_card.content_unavailable` (chưa có Card KB nghĩa đã `PUBLISHED` cho lá được bốc ở content version đang `ACTIVE`; không tạo reading) |

Lưu ý: endpoint này trả `503` cho đến khi có một `content_version` `ACTIVE` mà các đoạn nghĩa của lá được bốc đã `PUBLISHED`. Bản nháp KB nhập xong ở `DRAFT`; ADMIN duyệt và kích hoạt qua endpoint 19 đến 27.

### 12. GET `/readings`

Lịch sử xem bài của người gọi, mới nhất trước (sắp theo `created_at` giảm dần rồi `id` giảm dần; server quyết định thứ tự, không nhận sort). Chỉ trả reading của chính người gọi. Mỗi phần tử có chủ đề, kiểu trải, ngày, trạng thái và các lá đã bốc, không bao giờ có câu hỏi hay luận giải (muốn đọc thì gọi endpoint 13). Chỉ đọc, không `Idempotency-Key`, không trừ token.

| Query | Kiểu | Mặc định | Ràng buộc |
| --- | --- | --- | --- |
| `page` | integer | 0 | Từ 0 trở lên |
| `size` | integer | 20 | 1 đến 50 |

Thành công `200`: `{items: [...], page, size, totalItems, totalPages, hasNext}`. Mỗi phần tử: `{readingId: uuid, kind: "DAILY"|"SPREAD", spreadType: "ONE_CARD"|"THREE_CARD"|"FIVE_CARD"|"SEVEN_CARD", topic: string, timeFrame: string|null, drawDate: date|null, status: string, createdAt: instant, isContentPurged: boolean, cards: [{position, id, code, isReversed}]}`. `drawDate` chỉ có ở daily, `timeFrame` chỉ có ở `kind = SPREAD` (cùng giá trị với `horizon` của endpoint 16). `isContentPurged` là `true` khi nội dung đã bị xoá hoặc đã quá `question_expires_at`; lúc đó chỉ còn chủ đề, kiểu trải, ngày và lá. `cards` sắp theo vị trí trong trải (`DAILY`; `PAST`, `PRESENT`, `FUTURE`; `PAST`, `PRESENT`, `NEAR_FUTURE`, `ADVICE`, `OUTCOME`; hoặc `POSITION_1` đến `POSITION_n` cho trải 1 lá và 7 lá) và rỗng khi chưa bốc lá. Client phải chịu được giá trị enum mới (`SEVEN_CARD`, `POSITION_n`). Trang vượt quá trang cuối trả `items` rỗng.

| HTTP | Mã lỗi riêng |
| --- | --- |
| 400 | `error.invalid_param.is_invalid` kèm `errors[]` (`out_of_range` khi `page` < 0 hoặc `size` ngoài 1..50, `invalid_type` khi không phải số nguyên) |
| 403 | `error.auth.forbidden` (tài khoản không `ACTIVE`) |

### 13. GET `/readings/{readingId}`

Xem lại một reading của người gọi: metadata, các lá đã bốc và, khi câu hỏi còn trong thời hạn lưu, câu hỏi cùng luận giải đã lưu. Mở lại không gọi LLM và không bốc lại. Chỉ đọc, không ghi audit.

| Path | Kiểu | Ghi chú |
| --- | --- | --- |
| `readingId` | uuid | Không đúng định dạng UUID thì không khớp đường dẫn và trả `404` |

Thành công `200`: `{readingId, kind, spreadType, topic, timeFrame, drawDate, status, createdAt, questionExpiresAt: instant, isContentPurged, cards: [...], content: {...}|null}` (các field đầu giống endpoint 12). `content` là `{question: string|null, cardTexts: [{position, text, source: "LLM"|"KB_FALLBACK"}], overview: string|null, advice: [string]}`; `null` khi chưa lưu gì hoặc `isContentPurged` là `true`. `cardTexts` và `advice` rỗng cho tới khi có luận giải. Hiện chưa có API nào ghi luận giải: với daily vừa bốc `content` là `null`; với reading trải bài (endpoint 16) `content.question` có giá trị còn `cardTexts`, `overview`, `advice` rỗng.

| HTTP | Mã lỗi riêng |
| --- | --- |
| 403 | `error.auth.forbidden` (tài khoản không `ACTIVE`) |
| 404 | `error.resource.not_found` (reading không tồn tại, của người khác, hoặc `readingId` không phải UUID; ba trường hợp trả giống hệt nhau để không lộ sự tồn tại) |

Lưu ý: `GET /readings/daily` vẫn trả `405` (đường dẫn `daily` dành cho `POST`; `readingId` chỉ khớp chuỗi dạng UUID).

### 14. GET `/credits/wallet`

Xem ví token của người gọi kèm bảng giá hiện hành. Ví được tạo và quyết toán lười: lần chạm đầu tạo ví ở chu kỳ 1 với lượt cấp đầu tiên; mỗi lần đọc ví có thể làm hết hạn phần `free` của chu kỳ đã qua và cấp cho chu kỳ hiện tại nếu đủ điều kiện (xem [credit-wallet](../changelog/credit-wallet.md)). Kết quả như nhau dù gọi bao nhiêu lần, nên GET này có ghi DB vẫn an toàn. Không `Idempotency-Key`, không tính hạn mức.

Thành công `200`: `{freeBalance: number, paidBalance: number, totalBalance: number, cycleNo: number, cycleStartDate: date, cycleEndDate: date, nextGrantDate: date, nextGrantTokens: number, isNextGrantEligible: boolean, pricing: {priceVersion: string, spreads: [{spreadType, cardCount, cost}], questionSurcharge: number, minQuestions: number, maxQuestions: number}}`. Số token là `long`; các ngày theo `Asia/Ho_Chi_Minh`. Client hiển thị giá từ `pricing`, không tự cứng giá.

| HTTP | Mã lỗi riêng |
| --- | --- |
| 403 | `error.auth.forbidden` (tài khoản không `ACTIVE`) |

### 15. GET `/credits/ledger`

Sổ cái token của người gọi, mới nhất trước (server quyết định thứ tự). Chỉ trả dòng của chính người gọi. Chỉ đọc, không `Idempotency-Key`.

| Query | Kiểu | Mặc định | Ràng buộc |
| --- | --- | --- | --- |
| `page` | integer | 0 | Từ 0 trở lên |
| `size` | integer | 20 | 1 đến 50 |

Thành công `200`: `{items: [...], page, size, totalItems, totalPages, hasNext}`. Mỗi phần tử: `{id: number, type: "GRANT"|"DEBIT"|"REFUND"|"EXPIRE"|"TOPUP"|"ADJUST"|"REWARD", amount, freeDelta, paidDelta, balanceAfter, cycleNo, readingId: uuid|null, followupId: uuid|null, priceVersion: string|null, occurredAt: instant}`. Số có dấu: `DEBIT` và `EXPIRE` âm. `amount = freeDelta + paidDelta`.

| HTTP | Mã lỗi riêng |
| --- | --- |
| 400 | `error.invalid_param.is_invalid` kèm `errors[]` (`page`, `size` ngoài khoảng hoặc không phải số) |
| 403 | `error.auth.forbidden` (tài khoản không `ACTIVE`) |

### 16. POST `/readings`

Tạo một lượt trải bài (1, 3, 5 hoặc 7 lá) trong một bước và trừ token. Server xáo 78 lá bằng `SecureRandom`, ánh xạ các chỉ số người dùng chọn sang lá, quyết định xuôi/ngược theo `reversal_mode` của người dùng, lưu reading, lá và câu hỏi, rồi trừ token qua `CreditApi` trong cùng một transaction. Thiếu token thì rollback toàn bộ, không còn reading nào. Thứ tự bộ bài không bao giờ trả về; câu hỏi không được echo. Giá = giá nền của kiểu trải + phụ phí cho mỗi câu hỏi từ câu thứ 2 (xem `pricing` ở endpoint 14). Reading dừng ở `DRAWN`; chưa có luận giải, hỏi tiếp, bộ phân loại khủng hoảng.

| Header | Bắt buộc | Ghi chú |
| --- | --- | --- |
| `Idempotency-Key` | Có | UUID. Gửi lại cùng key và cùng nội dung trả `200` đúng reading cũ, không bốc lại, không trừ lần hai; đổi nội dung hoặc key đã thuộc daily trả `422` |

| Field body | Kiểu | Bắt buộc | Ràng buộc |
| --- | --- | --- | --- |
| `spreadType` | string | Có | `ONE_CARD`, `THREE_CARD`, `FIVE_CARD`, `SEVEN_CARD` |
| `topic` | string | Có | `LOVE`, `CAREER`, `FINANCE`, `FAMILY_RELATIONSHIPS`, `SELF`, `GENERAL` |
| `horizon` | string | Có | `ONE_WEEK`, `ONE_MONTH`, `THREE_MONTHS`, `SIX_MONTHS` (lưu vào `reading.time_frame`; `GET /readings` trả tên `timeFrame`) |
| `question` | string | Có | Không rỗng, tối đa 500 ký tự, không chứa ký tự NUL |
| `questionLimit` | integer | Có | Số câu hỏi trả trước (câu đầu nằm trong lượt trải); khoảng do server quyết, hiện 1 đến 3 |
| `picked` | integer[] | Có | Chỉ số lá úp 0 đến 77, không trùng, đúng bằng số lá của kiểu trải, theo thứ tự vị trí |

Thành công `201` (tạo mới) hoặc `200` (gửi lại cùng key): `{readingId: uuid, status: "DRAWN", spreadType, topic, horizon, questionLimit: number, creditCost: number, balance: number, cards: [{position, id, code, isReversed}]}`. `balance` là tổng số dư sau khi trừ; với `200` là số dư hiện tại. Vị trí: 3 lá `PAST`, `PRESENT`, `FUTURE`; 5 lá `PAST`, `PRESENT`, `NEAR_FUTURE`, `ADVICE`, `OUTCOME`; 1 lá và 7 lá `POSITION_1` đến `POSITION_n` (tên vị trí do sản phẩm quyết sau).

| HTTP | Mã lỗi riêng |
| --- | --- |
| 400 | `error.invalid_param.is_invalid` kèm `errors[]`, `error.invalid_request.malformed` (enum lạ, JSON hỏng), `error.idempotency_key.is_missing`, `error.idempotency_key.is_invalid`, `error.spread.picked_invalid` (sai độ dài hoặc trùng), `error.credit.question_limit_out_of_range` |
| 402 | `error.credit.insufficient_balance` (không lưu gì) |
| 403 | `error.auth.forbidden` (tài khoản không `ACTIVE`) |
| 409 | `error.idempotency_key.in_progress` (hai request cùng key chạm nhau, bên sau bị rollback; thử lại với cùng key) |
| 422 | `error.idempotency_key.is_reused`, `error.spread.reversal_mode_unsupported` (người dùng đang để `OPPOSITE`) |
| 503 | `error.spread.content_unavailable` (chưa có content version `ACTIVE`) |

### 17. GET `/admin/llm-providers`

Liệt kê cấu hình 3 LLM provider (`openai`, `claude`, `deepseek`). Chỉ `ROLE_ADMIN`; website quản trị. Chưa có LLM client gọi mạng; đây chỉ là cấu hình. API key không nằm trong DB hay response: DB chỉ giữ tên biến môi trường (`apiKeyEnv`).

Thành công `200`: mảng sắp theo `priority` rồi `code`, mỗi phần tử `{code, enabled: boolean, model, timeoutMs, maxOutputTokens, priority, apiKeyEnv, keyPresent: boolean, revision: number, updatedBy: uuid|null, updatedAt: instant}`. `keyPresent` là biến môi trường `apiKeyEnv` có giá trị khác rỗng (không bao giờ trả giá trị).

| HTTP | Mã lỗi riêng |
| --- | --- |
| 403 | `error.auth.forbidden` (không phải ADMIN) |

### 18. PUT `/admin/llm-providers/{code}`

Thay toàn bộ cấu hình của một provider; bắt buộc gửi `revision` đã đọc (compare-and-set: `UPDATE ... WHERE code = :code AND revision = :revision`). Chỉ `ROLE_ADMIN`. Audit `LLM_PROVIDER_UPDATED` (actor `STAFF`, chỉ chứa các field đổi và `revision`, không có key hay nội dung người dùng).

| Path | Kiểu | Ghi chú |
| --- | --- | --- |
| `code` | string | `openai`, `claude`, `deepseek`; mã khác trả `404` |

| Header | Bắt buộc | Ghi chú |
| --- | --- | --- |
| `Idempotency-Key` | Có | UUID. Gửi lại cùng key sau khi đã thành công trả lại kết quả đã lưu, không sửa lần hai; chỉ nhớ key của lần ghi gần nhất trên dòng đó |

| Field body | Kiểu | Bắt buộc | Ràng buộc |
| --- | --- | --- | --- |
| `enabled` | boolean | Có | Bật khi `keyPresent = false` bị từ chối; tắt luôn được |
| `model` | string | Có | Tối đa 64 ký tự, `^[A-Za-z0-9][A-Za-z0-9._:/-]*$` |
| `timeoutMs` | integer | Có | Khoảng cấu hình (mặc định 1000 đến 120000) |
| `maxOutputTokens` | integer | Có | Khoảng cấu hình (mặc định 256 đến 32768) |
| `priority` | integer | Có | 1 đến 100 |
| `apiKeyEnv` | string | Có | `^LLM_[A-Z0-9_]+_API_KEY$`, tối đa 64 ký tự |
| `revision` | integer | Có | Từ 1; phải bằng revision hiện tại |

Thành công `200`: một phần tử dạng endpoint 17, `revision` tăng 1.

| HTTP | Mã lỗi riêng |
| --- | --- |
| 400 | `error.invalid_param.is_invalid` kèm `errors[]`, `error.invalid_request.malformed`, `error.idempotency_key.is_missing`, `error.idempotency_key.is_invalid` |
| 403 | `error.auth.forbidden` (không phải ADMIN) |
| 404 | `error.llm_provider.not_found` |
| 409 | `error.llm_provider.revision_conflict` |
| 422 | `error.llm_provider.key_not_present`, `error.llm_provider.timeout_out_of_range`, `error.llm_provider.max_output_out_of_range`, `error.idempotency_key.is_reused` |

### 19. GET `/admin/content/versions`

Danh sách content version Card KB, mới nhất trước, tối đa 100, kèm số đoạn nghĩa theo trạng thái. Chỉ `ROLE_ADMIN`; website quản trị.

Thành công `200`: mảng `{id: number, label, status: "DRAFT"|"ACTIVE"|"RETIRED", activatedAt: instant|null, createdAt: instant, draftCount, reviewedCount, publishedCount}`.

| HTTP | Mã lỗi riêng |
| --- | --- |
| 403 | `error.auth.forbidden` (không phải ADMIN) |

### 20. GET `/admin/content/versions/{versionId}/coverage`

Độ phủ của một version so với các chủ đề bắt buộc (`t3tarot.kb-admin.required-topics`, mặc định `GENERAL`). Version đủ điều kiện kích hoạt khi mọi (lá x 2 chiều x chủ đề bắt buộc) là đoạn `PUBLISHED`.

Thành công `200`: `{versionId, label, status, requiredTopics: [string], requiredSegmentCount: number, publishedSegmentCount: number, isComplete: boolean, draftCount, reviewedCount, publishedCount, missing: [{cardId, orientation: "UPRIGHT"|"REVERSED", topic, status: string|null}]}`. Với chủ đề `GENERAL`, `requiredSegmentCount` là 156 (78 x 2).

| HTTP | Mã lỗi riêng |
| --- | --- |
| 403 | `error.auth.forbidden` (không phải ADMIN) |
| 404 | `error.resource.not_found` (version lạ) |

### 21. POST `/admin/content/versions/{versionId}/activate`

Kích hoạt một version `DRAFT` có đủ đoạn bắt buộc `PUBLISHED` (có `reviewed_by`, `reviewed_at`, `published_at`). Cùng một transaction: `ACTIVE` cũ thành `RETIRED`, version này thành `ACTIVE`; version `ACTIVE` hoặc `RETIRED` bất biến sau đó. Hai lần kích hoạt đồng thời: đúng một bên thắng. Không có body. Gọi lại sau khi đã thành công trả `409` (version không còn `DRAFT`), không phát lại kết quả cũ. Audit `KB_VERSION_ACTIVATED`. Sau khi kích hoạt, endpoint 11 và 16 hết trả `503`.

| Header | Bắt buộc | Ghi chú |
| --- | --- | --- |
| `Idempotency-Key` | Có | UUID; kiểm định dạng và ghi vào audit, chưa dùng để phát lại |

Thành công `200`: `{versionId: number, label, activatedAt: instant, previousActiveVersionId: number|null}`.

| HTTP | Mã lỗi riêng |
| --- | --- |
| 400 | `error.idempotency_key.is_missing`, `error.idempotency_key.is_invalid` |
| 403 | `error.auth.forbidden` (không phải ADMIN) |
| 404 | `error.resource.not_found` |
| 409 | `error.content_version.invalid_transition` (không phải `DRAFT`), `error.content_version.incomplete` (thiếu đoạn bắt buộc), `error.content_version.activation_conflict` (version khác vừa thành `ACTIVE`) |

### 22. GET `/admin/content/versions/{versionId}/meanings`

Liệt kê đoạn nghĩa của một version, có lọc và phân trang offset; không trả `body`. Thứ tự do server quyết (lá, chiều, chủ đề).

| Query | Kiểu | Mặc định | Ràng buộc |
| --- | --- | --- | --- |
| `status` | string | | `DRAFT`, `REVIEWED`, `PUBLISHED` |
| `topic` | string | | Một trong 6 chủ đề |
| `orientation` | string | | `UPRIGHT`, `REVERSED` |
| `cardId` | integer | | 0 đến 77 |
| `page` | integer | 0 | Từ 0 trở lên |
| `size` | integer | 20 | 1 đến 50 |

Thành công `200`: `{items: [...], page, size, totalItems, totalPages, hasNext}`. Mỗi phần tử: `{id: number, cardId, cardCode, orientation, topic, status, draftedBy, reviewedBy: string|null, reviewedAt: instant|null, publishedAt: instant|null, updatedAt: instant}`.

| HTTP | Mã lỗi riêng |
| --- | --- |
| 400 | `error.invalid_param.is_invalid` kèm `errors[]` (enum, `cardId`, phân trang) |
| 403 | `error.auth.forbidden` (không phải ADMIN) |
| 404 | `error.resource.not_found` (version lạ) |

### 23. GET `/admin/content/versions/{versionId}/meanings/{meaningId}`

Chi tiết một đoạn nghĩa: từ khoá, nội dung, các lớp nghĩa (`senses`) và dữ liệu duyệt.

Thành công `200`: `{id, cardId, cardCode, orientation, topic, status, draftedBy, reviewedBy, reviewedAt, publishedAt, updatedAt, keywords: [string], body: string, senses: [{type, meaning}], reviewNote: string|null}`.

| HTTP | Mã lỗi riêng |
| --- | --- |
| 403 | `error.auth.forbidden` (không phải ADMIN) |
| 404 | `error.resource.not_found` (đoạn lạ hoặc thuộc version khác) |

### 24. POST `/admin/content/versions/{versionId}/meanings/{meaningId}/approve`

Duyệt một đoạn `DRAFT`: sang `REVIEWED`, hoặc thẳng `PUBLISHED` khi `publish = true`; compare-and-set theo `status`, người duyệt là người gọi. Chỉ đoạn của version `DRAFT` đổi được. Lá nhạy cảm (`t3tarot.kb-admin.sensitive-card-ids`, mặc định 13, 15, 16) bắt buộc `reviewNote`. Hai admin duyệt cùng một đoạn: một bên thắng, bên kia `409`. Gọi lại sau khi đã thành công trả `409`. Audit `KB_MEANING_REVIEWED`.

| Header | Bắt buộc | Ghi chú |
| --- | --- | --- |
| `Idempotency-Key` | Có | UUID; ghi vào audit, chưa dùng để phát lại |

| Field body (tuỳ chọn, có thể bỏ cả body) | Kiểu | Ràng buộc |
| --- | --- | --- |
| `publish` | boolean | Mặc định `false` |
| `reviewNote` | string | Tối đa 1000 ký tự; bắt buộc với lá nhạy cảm |

Thành công `200`: chi tiết đoạn sau khi đổi (dạng endpoint 23).

| HTTP | Mã lỗi riêng |
| --- | --- |
| 400 | `error.idempotency_key.is_missing`, `error.idempotency_key.is_invalid`, `error.invalid_param.is_invalid`, `error.invalid_request.malformed` |
| 403 | `error.auth.forbidden` (không phải ADMIN) |
| 404 | `error.resource.not_found` |
| 409 | `error.content_version.not_editable` (version không phải `DRAFT`), `error.card_meaning.invalid_transition` (đoạn không còn `DRAFT`) |
| 422 | `error.card_meaning.review_note_required` |

### 25. POST `/admin/content/versions/{versionId}/meanings/{meaningId}/publish`

Chuyển một đoạn `REVIEWED` sang `PUBLISHED` (compare-and-set theo `status`). Không body. Không cần ghi chú mới với lá nhạy cảm đã `REVIEWED`. Audit `KB_MEANING_PUBLISHED`.

| Header | Bắt buộc | Ghi chú |
| --- | --- | --- |
| `Idempotency-Key` | Có | UUID; ghi vào audit, chưa dùng để phát lại |

Thành công `200`: chi tiết đoạn sau khi đổi (dạng endpoint 23).

| HTTP | Mã lỗi riêng |
| --- | --- |
| 400 | `error.idempotency_key.is_missing`, `error.idempotency_key.is_invalid` |
| 403 | `error.auth.forbidden` (không phải ADMIN) |
| 404 | `error.resource.not_found` |
| 409 | `error.content_version.not_editable`, `error.card_meaning.invalid_transition` (đoạn không phải `REVIEWED`) |

### 26. POST `/admin/content/versions/{versionId}/meanings/bulk-approve`

Duyệt đồng loạt đoạn `DRAFT` của một version. Chọn bằng đúng một trong `meaningIds` hoặc `filter`. Mỗi đoạn là một compare-and-set riêng nên một đoạn lỗi không chặn các đoạn khác. Lá nhạy cảm không bao giờ vào duyệt đồng loạt. Tối đa `t3tarot.kb-admin.bulk-max-size` đoạn mỗi lần (mặc định 50). Audit một dòng `KB_MEANING_REVIEWED` cho mỗi đoạn đổi.

| Header | Bắt buộc | Ghi chú |
| --- | --- | --- |
| `Idempotency-Key` | Có | UUID; ghi vào audit, chưa dùng để phát lại |

| Field body | Kiểu | Bắt buộc | Ràng buộc |
| --- | --- | --- | --- |
| `meaningIds` | integer[] | Một trong hai | Id trùng chỉ xử lý một lần |
| `filter` | object | Một trong hai | `{topic?, orientation?, cardId?}`; xử lý một lô, trả `hasMore` để gọi lặp |
| `publish` | boolean | Không | Mặc định `false`; `true` đi thẳng sang `PUBLISHED` |
| `reviewNote` | string | Không | Tối đa 1000 ký tự, lưu trên mọi đoạn được duyệt |

Thành công `200`: `{updatedCount: number, updatedIds: [number], skipped: [{meaningId, code}], hasMore: boolean}`. `code` của `skipped` là `error.resource.not_found`, `error.card_meaning.invalid_transition` hoặc `error.card_meaning.requires_individual_review`. `hasMore` chỉ có nghĩa ở chế độ `filter`.

| HTTP | Mã lỗi riêng |
| --- | --- |
| 400 | `error.idempotency_key.is_missing`, `error.idempotency_key.is_invalid`, `error.invalid_param.is_invalid` (cả hai hoặc không có `meaningIds` và `filter`, quá nhiều id) |
| 403 | `error.auth.forbidden` (không phải ADMIN) |
| 404 | `error.resource.not_found` (version lạ) |
| 409 | `error.content_version.not_editable` |

### 27. POST `/admin/content/versions/{versionId}/meanings/bulk-publish`

Chuyển đồng loạt đoạn `REVIEWED` sang `PUBLISHED`; cùng quy tắc chọn, giới hạn và compare-and-set riêng từng đoạn như endpoint 26. Audit `KB_MEANING_PUBLISHED` cho mỗi đoạn đổi.

| Header | Bắt buộc | Ghi chú |
| --- | --- | --- |
| `Idempotency-Key` | Có | UUID; ghi vào audit, chưa dùng để phát lại |

| Field body | Kiểu | Bắt buộc | Ràng buộc |
| --- | --- | --- | --- |
| `meaningIds` | integer[] | Một trong hai | Như endpoint 26 |
| `filter` | object | Một trong hai | `{topic?, orientation?, cardId?}` |

Thành công `200`: như endpoint 26.

| HTTP | Mã lỗi riêng |
| --- | --- |
| 400 | `error.idempotency_key.is_missing`, `error.idempotency_key.is_invalid`, `error.invalid_param.is_invalid` |
| 403 | `error.auth.forbidden` (không phải ADMIN) |
| 404 | `error.resource.not_found` (version lạ) |
| 409 | `error.content_version.not_editable` |

### 28. GET `/users/me`

Hồ sơ của người gọi. `userId` lấy từ token. Chỉ đọc, không `Idempotency-Key`. Không log username, email, tên hiển thị, số điện thoại, ngày sinh.

Thành công `200`: `{userId: uuid, username: string|null, displayName: string|null, email: string|null, reversalMode: "OFF"|"BLOCKED"|"OPPOSITE", questionRetentionDays: integer, readingCount: long, createdAt: instant, phone: string|null, avatarCode: string|null, birthDate: date|null, zodiacSign: string|null}`.

- `phone`: số điện thoại liên hệ dạng E.164 đúng như đã lưu (ví dụ `+84912345678`), chưa xác minh, không duy nhất; `null` khi chưa đặt hoặc đã xoá.
- `avatarCode`: mã avatar đã chọn từ bộ có sẵn (xem endpoint 31); `null` khi chưa chọn.
- `birthDate`: ngày sinh dương lịch `yyyy-MM-dd`; `null` khi chưa đặt.
- `zodiacSign`: cung hoàng đạo suy ra khi đọc từ `birthDate` (không lưu cột), một trong `ARIES`, `TAURUS`, `GEMINI`, `CANCER`, `LEO`, `VIRGO`, `LIBRA`, `SCORPIO`, `SAGITTARIUS`, `CAPRICORN`, `AQUARIUS`, `PISCES`; `null` khi `birthDate` là `null`. Bảng cố định theo dương lịch, không đổi theo năm (giả định theo thông lệ): ARIES 21/3-19/4, TAURUS 20/4-20/5, GEMINI 21/5-20/6, CANCER 21/6-22/7, LEO 23/7-22/8, VIRGO 23/8-22/9, LIBRA 23/9-22/10, SCORPIO 23/10-21/11, SAGITTARIUS 22/11-21/12, CAPRICORN 22/12-19/1, AQUARIUS 20/1-18/2, PISCES 19/2-20/3 (29/2 thuộc PISCES).
- Bốn field mới luôn có mặt trong body, `null` với tài khoản chưa đặt (kể cả tài khoản tạo trước khi có field).

- `username`: tên đăng nhập của đăng nhập mật khẩu (giữ nguyên chữ hoa thường khi đăng ký); `null` khi tài khoản không có đăng nhập mật khẩu (chỉ Google).
- `email`: `email_normalized` (chữ thường, đầy đủ, không che) của identity đã xác minh (`verified_at` có giá trị), ưu tiên `EMAIL` rồi `GOOGLE`; `null` khi chưa có identity nào đã xác minh. Không có `maskedEmail`.
- `displayName`: `null` khi chưa đặt. `reversalMode`, `questionRetentionDays` (7 đến 30), `createdAt` lấy từ tài khoản.
- `readingCount`: số reading của người gọi ở mọi trạng thái (daily và trải bài), cùng cách đếm với `totalItems` của endpoint 12.

| HTTP | Mã lỗi riêng |
| --- | --- |
| 403 | `error.auth.forbidden` (tài khoản không `ACTIVE`) |

### 29. PATCH `/users/me`

Sửa hồ sơ của người gọi: tên hiển thị, chế độ lá ngược, số điện thoại, avatar, ngày sinh. Nhận bất kỳ tập con nào của năm field; field vắng mặt hoặc `null` giữ nguyên; phải có ít nhất một field có giá trị. Với `phone`, `avatarCode`, `birthDate`, chuỗi rỗng `""` là xoá giá trị (đặt cột về `NULL`) và tính là "có field"; `displayName: ""` vẫn là lỗi.

| Header | Bắt buộc | Ghi chú |
| --- | --- | --- |
| `Idempotency-Key` | Có | UUID; chỉ kiểm định dạng, không lưu |

| Field body | Kiểu | Bắt buộc | Ràng buộc |
| --- | --- | --- | --- |
| `displayName` | string | Không | Cắt khoảng trắng hai đầu trước; sau đó không rỗng, tối đa 40 code point Unicode (một emoji tính 1), không chứa ký tự điều khiển hay xuống dòng (`Cc`, `Zl`, `Zp`) |
| `reversalMode` | string | Không | `OFF` hoặc `BLOCKED`; `OPPOSITE` nhận về `422` |
| `phone` | string | Không | `""` xoá. Bỏ khoảng trắng, dấu chấm, dấu gạch ngang, ngoặc đơn; nếu bắt đầu bằng `0` và đúng 10 chữ số thì thành `+84` cộng 9 chữ số sau số 0; nếu bắt đầu bằng `+` thì phải khớp `^\+[1-9][0-9]{7,14}$`; dạng khác không hợp lệ. Chuỗi gốc dài quá 32 ký tự không hợp lệ. Lưu dạng đã chuẩn hoá (giả định: nhận số nước ngoài dạng E.164, chưa xác nhận với sản phẩm) |
| `avatarCode` | string | Không | `""` xoá. Phải đúng một mã trong danh sách cho phép (`t3tarot.identity.profile.avatar-codes`, biến `PROFILE_AVATAR_CODES`, mặc định tạm `AVATAR_01` đến `AVATAR_12`), phân biệt hoa thường, không cắt khoảng trắng. Danh sách đọc qua endpoint 31 |
| `birthDate` | string | Không | `""` xoá. Chỉ `yyyy-MM-dd` (ISO-8601, dương lịch), từ `1900-01-01` đến hôm nay theo `Asia/Ho_Chi_Minh` (`VietnamClock`), hôm nay được chấp nhận |

`zodiacSign` chỉ đọc, không nhận ở `PATCH` (field gửi lên bị bỏ qua). Không đổi được `questionRetentionDays`: field lạ trong body bị bỏ qua (Spring Boot tắt `FAIL_ON_UNKNOWN_PROPERTIES`; đã kiểm bằng test chạy), nên body chỉ có field đó giống body rỗng và trả `400`. Một câu `WITH u AS (UPDATE ... WHERE id = :userId AND status = 'ACTIVE' RETURNING ...) SELECT ...` ghi mọi field (`COALESCE` giữ giá trị cũ cho `displayName`, `reversalMode`; cờ "có cung cấp" cho từng cột mới để phân biệt "không đổi" với "xoá về `NULL`"), nên hai PATCH song song của hai field khác nhau cùng thắng. Mọi field được kiểm trước khi ghi; một field sai thì không field nào được ghi, và mọi field sai của cùng request được báo cùng lúc. Đổi `reversalMode` chỉ ảnh hưởng bài bốc sau, không đổi gì ở reading cũ. App cũ chỉ gửi `displayName` hoặc `reversalMode` chạy y như trước; body trả về có thêm bốn field mới (nullable).

`phone` và `birthDate` là dữ liệu cá nhân: không đưa vào log, audit, metric label; `toString()` của request và entity không in chúng.

Gửi lại cùng request an toàn (gán giá trị tuyệt đối, kết quả giống nhau) vì không lưu `Idempotency-Key`; hệ quả: request cũ gửi lại sau khi thiết bị khác đã đổi cùng field sẽ ghi đè lại giá trị mới.

Thành công `200`: đúng body của endpoint 28 (gồm `readingCount` và bốn field mới).

| HTTP | Mã lỗi riêng |
| --- | --- |
| 400 | `error.idempotency_key.is_missing`, `error.idempotency_key.is_invalid`; `error.invalid_param.is_invalid` kèm `errors: [{field, code}]`: `displayName` với `error.invalid_param.length_out_of_range` (rỗng sau khi cắt, hoặc quá 40) hoặc `error.invalid_param.invalid_format` (ký tự điều khiển, xuống dòng); `phone` với `error.invalid_param.invalid_format`; `avatarCode` với `error.invalid_param.is_invalid` (ngoài danh sách); `birthDate` với `error.invalid_param.invalid_format` (không phải `yyyy-MM-dd` hợp lệ) hoặc `error.invalid_param.out_of_range` (trước `1900-01-01` hoặc sau hôm nay); không kèm `errors` khi không có field nào mang giá trị; `error.invalid_request.malformed` (không phải JSON, hoặc `reversalMode` không phải `OFF`, `BLOCKED`, `OPPOSITE`) |
| 403 | `error.auth.forbidden` (tài khoản không `ACTIVE`) |
| 415 | `error.http.unsupported_media_type` |
| 422 | `error.profile.reversal_mode_unsupported` (`reversalMode` là `OPPOSITE`) |

### 30. GET `/users/me/stats`

Thống kê của người gọi, tính lại từ dữ liệu ở mỗi lần gọi, không cache. Chỉ đọc, không `Idempotency-Key`. Mọi truy vấn kèm `user_id`.

Thành công `200`: `{readingCount: long, streakDays: integer, followupCount: long, memberDays: long, topics: [{topic: string, percent: integer}], topCards: [{cardCode: string, count: long}]}`.

- `readingCount`: như endpoint 28.
- `streakDays`: số ngày liên tiếp có bài `DAILY` theo `draw_date` (ngày giờ Việt Nam). Hôm nay đã bốc thì đếm lùi từ hôm nay; chưa bốc thì đếm lùi từ hôm qua; hôm qua cũng không có thì `0`. Mốc "hôm nay" là `Asia/Ho_Chi_Minh`, cắt 00:00.
- `followupCount`: tổng `followup_count` trên reading của người gọi (hiện là `0`).
- `memberDays`: số ngày giữa ngày (giờ Việt Nam) tạo tài khoản và hôm nay; ngày đăng ký là `0`.
- `topics`: chỉ tính bài `SPREAD` (daily luôn `GENERAL` nên bị loại), mọi trạng thái. Tối đa 3 topic nhiều nhất (`count` giảm dần rồi tên tăng dần), phần còn lại gộp thành `"OTHER"` (đặt cuối, chỉ có khi có trên 3 topic khác nhau). `percent` là số nguyên, tổng đúng 100 (phần dư lớn nhất, đồng hạng phần dư thì phần tử đứng trước thắng). Không có bài trải: `[]`. Client phải chịu được `topic = "OTHER"` (không thuộc `MeaningTopic`).
- `topCards`: tối đa 3 lá được bốc nhiều nhất trên mọi reading (daily và trải, không phân biệt xuôi hay ngược), `count` giảm dần rồi `card.id` tăng dần; `cardCode` là mã lá thật (ví dụ `THE_FOOL`). Không có dữ liệu: `[]`.

| HTTP | Mã lỗi riêng |
| --- | --- |
| 403 | `error.auth.forbidden` (tài khoản không `ACTIVE`) |

### 31. GET `/users/me/avatars`

Danh sách mã avatar hợp lệ và mã đang chọn của người gọi, để client dựng màn chọn avatar. `userId` lấy từ token. Chỉ đọc, không `Idempotency-Key`, không cache. Một câu `SELECT avatar_code FROM app_user WHERE id = :userId AND status = 'ACTIVE'`. Không trả URL ảnh: client tự dựng ảnh từ mã.

Thành công `200`: `{avatarCodes: string[], selectedCode: string|null}`.

- `avatarCodes`: đúng danh sách cấu hình `t3tarot.identity.profile.avatar-codes` (mặc định tạm `AVATAR_01` đến `AVATAR_12`), giữ nguyên thứ tự cấu hình, bỏ mã trùng. Mọi mã trong danh sách đều được `PATCH /users/me` (endpoint 29) chấp nhận.
- `selectedCode`: `avatar_code` đang lưu của người gọi; `null` khi chưa chọn hoặc đã xoá. Có thể không còn nằm trong `avatarCodes` nếu quản trị đổi danh sách sau khi người dùng đã chọn.

| HTTP | Mã lỗi riêng |
| --- | --- |
| 403 | `error.auth.forbidden` (tài khoản không `ACTIVE`) |

### Trang HTML xác minh email (không tính vào thống kê)

`GET /auth/email/verify-page?token=...` và `POST /auth/email/verify-page` (form `application/x-www-form-urlencoded`, field `token`). Đây là trang HTML phía server mà link trong mail xác minh trỏ tới; ẩn khỏi Swagger (`@Hidden`), công khai (có trong `t3tarot.security.public-paths`), không áp CORS (`t3tarot.security.cors.excluded-paths`). `GET` chỉ hiển thị nút xác nhận (token sai định dạng hoặc thiếu thì hiển thị trang kết quả `400`); `POST` mới xác minh và trả trang kết quả `200` (`VERIFIED`, `ALREADY_VERIFIED`) hoặc `400` (`LINK_USED`, `LINK_EXPIRED`, `LINK_INVALID`). Trả header `Content-Security-Policy` và `Referrer-Policy: no-referrer`. Trang có liên kết về đăng nhập, gửi lại mail và trang chủ của website (`APP_WEB_BASE_URL` cùng `APP_WEB_LOGIN_PATH`, `APP_WEB_RESEND_PATH`, `APP_WEB_HOME_PATH`); link trong mail dựng từ `APP_PUBLIC_BASE_URL`. Không có file Bruno hay curl.

## Quy tắc cập nhật file này

- Thêm endpoint: thêm một dòng vào "Bảng tổng hợp" (số thứ tự kế tiếp là 32, tăng dần, không đánh lại số cũ, cột Curl trỏ tới file happy case trong `curl/<module>/` ở gốc repo; file `.bru` cùng số ở `bruno/<module>/`), sửa "Thống kê", thêm mục "Chi tiết" cùng số, sửa "Tổng" và ngày cập nhật ở đầu file.
- Sửa endpoint: sửa đè dòng và mục chi tiết cho đúng hành vi hiện hành; không ghi lịch sử (git giữ lịch sử, changelog ghi lý do).
- Bỏ endpoint (chỉ khi không còn client nào dùng): đổi cột "Trạng thái" thành "Đã gỡ" kèm ngày, giữ số thứ tự; đánh dấu field cũ là "deprecated" khi field chỉ bị thay thế.
- Chỉ ghi điều có trong code; không ghi token, khoá, dữ liệu người dùng thật, nội dung câu hỏi hay luận giải. Ví dụ dùng dữ liệu giả.
- Khớp với Swagger annotation (`.claude/references/swagger.md`) và changelog của feature.
