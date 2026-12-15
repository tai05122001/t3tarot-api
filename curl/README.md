# Curl happy case

Mỗi endpoint có một file curl gọi happy case: `curl/<module>/<NN>-<tên>.curl`, `NN` trùng số thứ tự trong `docs/api/endpoints.md`. Mỗi file đúng một lệnh curl.

Dùng với Bruno thì mở collection `bruno` (xem [README](../bruno/README.md)), không cần import curl. Curl ở đây để gọi từ terminal hoặc dán vào Bruno bằng **New Request → From cURL** khi cần.

## Biến

URL ghi thẳng `http://localhost:8080` để bộ đọc cURL của Bruno nhận được. Các giá trị lấy từ response trước để dạng `{{tên}}`; gọi bằng terminal thì thay tay:

| Chỗ giữ | Lấy từ |
| --- | --- |
| `{{accessToken}}`, `{{refreshToken}}` | Response của `02-login`, `03-social-google`, `04-refresh` |
| `{{sessionId}}` | Response của `07-sessions-list` |
| `{{readingId}}` | Response của `11-daily-card` (`readingId`) hoặc `12-reading-history` (`items[0].readingId`) |
| `{{readingId}}` (sau `16-spread-reading`) | Response của `16-spread-reading` (`readingId`) |
| `{{kbVersionId}}` | Response của `19-kb-versions-list` (`[0].id`) |
| `{{kbMeaningId}}` | Response của `22-kb-meanings-list` (`items[0].id`) |
| `{{llmProviderRevision}}` | Response của `17-llm-providers-list` (`[0].revision`) hoặc `18-llm-provider-update` (`revision`); đường dẫn của `18` ghi sẵn `openai` |
| `{{verificationToken}}` | Token trong mail xác minh |
| `{{googleIdToken}}` | ID token Google thật từ client |
| `{{$guid}}` | UUID mới cho `Idempotency-Key` (trong Bruno là biến động; ở terminal thay bằng UUID bất kỳ) |

Thứ tự chạy và cách xác minh email ở local: xem mục "Thứ tự chạy" trong [README của collection Bruno](../bruno/README.md).

Thứ tự gọi nhóm mới (cùng thứ tự với Bruno):

- Ví và trải bài: `02-login` (lấy token), `14-credit-wallet`, `16-spread-reading` (`503` cho tới khi có content version `ACTIVE`; mỗi `Idempotency-Key` mới là một reading mới và trừ token), `15-credit-ledger`.
- Hồ sơ và thống kê: `02-login` (lấy token), `28-profile-view`, `29-profile-update` (gửi cùng request lại an toàn, key không được lưu), `30-user-stats`.
- Admin (`17` đến `27`): cần token của tài khoản có role `ADMIN`. Chưa có API cấp quyền; cấp bằng SQL rồi đăng nhập lại để token mang claim mới (câu SQL ở mục "Thứ tự chạy (admin)" của README Bruno). Token `USER` nhận `403`. Duyệt KB: `19` (lấy `kbVersionId`), `20`, `22` (lấy `kbMeaningId`), `23`, rồi `24` hoặc `26`, `25` hoặc `27`, kiểm `20` đến khi `isComplete` là `true`, cuối cùng `21`. Cấu hình provider: `17` rồi `18`.

## Quy tắc khi thêm hoặc sửa

- Chỉ happy case, một lệnh curl mỗi file, nhiều dòng nối bằng `\`.
- URL dùng `http://localhost:8080`; token, id và giá trị lấy từ response trước dùng `{{tên}}`; `Idempotency-Key` dùng `{{$guid}}`.
- Dữ liệu giả, khớp với file `.bru` cùng số; không token, khoá, dữ liệu người dùng thật.
- Endpoint đổi hợp đồng thì sửa file curl và file `.bru` trong cùng task.
