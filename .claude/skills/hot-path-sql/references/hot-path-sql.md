# Đường ghi nóng

Đường ghi nóng là mọi câu ghi quyết định hạn mức (số dư token, câu hỏi tiếp), lá bài, trạng thái hoặc hoàn lượt và hoàn token. Chúng viết bằng `JdbcClient` với SQL có điều kiện; Hibernate chỉ dùng cho CRUD thường. Nguồn: ERD mục 8 (Q1, Q3 đến Q6 đã chạy thử với request song song thật trên PostgreSQL 16 ở bản 18/11/2026) và `CreditWalletHotPathRepository` (Q2). Nếu ERD hoặc code đổi thì cập nhật file này.

## Vì sao không dùng Hibernate ở đây

- Đọc–sửa–ghi: 2 request cùng `findById` thấy `followup_count = 2`, cùng ghi 3, cùng gọi LLM, vượt hạn mức.
- Mất cập nhật sau native query: entity trong persistence context còn giá trị cũ, một `save()` khác flush ghi đè bộ đếm.
- Không lỗi, không exception; chỉ lộ ra khi đối soát số liệu.

## Quy tắc

1. Chỉ class `*HotPathRepository` trong module sở hữu bảng được ghi các cột nóng, bằng `JdbcClient`.
2. Mỗi quyết định là một câu lệnh duy nhất; điều kiện nằm trong `WHERE`. Kết quả đọc từ số dòng cập nhật hoặc `RETURNING`, không kiểm trước rồi ghi sau.
3. Chuyển trạng thái = compare-and-set: `UPDATE ... WHERE status = :cũ`.
4. Luôn kèm `user_id` trong điều kiện (chặn IDOR). Bài của người khác trả 404, không trả 403.
5. 0 dòng là kết quả nghiệp vụ hợp lệ ("Sắp có", "đã có lá", "hết lượt"), không ném exception chung.
6. Entity Hibernate của `Reading` không map setter cho `followup_count`, `status`, `interpret_attempts`, `lease_*`; các cột này dùng `@Column(updatable = false)`.
7. Hạn mức và số liệu của ví (số câu hỏi, giá, 50 token, chu kỳ 7 ngày) lấy từ cấu hình (`t3tarot.credit.*`) hoặc cột snapshot của reading, không viết cứng trong SQL.
8. Không giữ transaction qua lời gọi LLM.

## Các câu lệnh

### Q1 — Daily: tạo nếu chưa có, rồi đọc lại

```sql
INSERT INTO reading (id, user_id, kind, spread_type, topic, draw_date, status,
                     reversal_mode, deck_id, content_version_id, question_expires_at, drawn_at)
VALUES (:id, :uid, 'DAILY', 'ONE_CARD', 'GENERAL', :vn_today, 'DRAWN',
        :reversal_mode, :deck_id, :cv_id, :expires_at, now())
ON CONFLICT (user_id, draw_date) WHERE kind = 'DAILY' DO NOTHING
RETURNING id;
```

0 dòng nghĩa là đã có lá hôm nay: đọc lại, không bốc lại. `:vn_today` luôn lấy từ `VietnamClock.today()`.

### Q2 — Trừ token: quyết toán chu kỳ, kiểm số dư và trừ

Nguồn: `CreditWalletHotPathRepository` (module `credit`); câu lệnh thật dài, dưới đây là khung rút gọn.

```sql
WITH old AS MATERIALIZED (
    SELECT user_id, free_balance, paid_balance, cycle_no, cycle_start
    FROM credit_wallet WHERE user_id = :uid FOR UPDATE
), target AS (
    -- chu kỳ đích từ ngày tạo tài khoản (giờ VN), :today và :cycleDays
), settled AS (
    -- sang chu kỳ mới: EXPIRE phần free cũ; GRANT :grantTokens nếu có user_daily_activity
    -- trong :maxInactiveDays ngày trước cycle_start
), decided AS (
    SELECT (NOT :debit_already_seen AND settled_free + paid_balance >= :cost) AS is_debited FROM settled
), upd AS (
    UPDATE credit_wallet w SET free_balance = ..., paid_balance = ..., cycle_no = ..., cycle_start = ...
    FROM plan p WHERE w.user_id = p.user_id AND (p.is_rolled OR p.has_op)
), written AS (
    INSERT INTO credit_ledger (user_id, entry_type, amount, free_delta, paid_delta, balance_after, cycle_no,
                               reading_id, idempotency_key, price_version, occurred_at)
    SELECT ... FROM entries ORDER BY seq
)
SELECT op_status, free_balance, paid_balance, cycle_no, cycle_start FROM plan;
```

- Một câu duy nhất khoá dòng ví, quyết toán chu kỳ lười, kiểm `free + paid >= :cost`, trừ `free` trước rồi `paid`, ghi sổ cái (EXPIRE, GRANT, DEBIT theo thứ tự). `op_status`: `CHARGED`, `ALREADY_CHARGED` (cùng `idempotency_key` đã có dòng DEBIT, không trừ lần hai), `INSUFFICIENT_BALANCE` (HTTP 402).
- Chạy cùng transaction với tạo reading (reading phải vào trước vì `credit_ledger.reading_id` có khoá ngoại). Thiếu token thì rollback cả reading, EXPIRE và GRANT; lần chạm sau tính lại giống hệt.
- Hoàn token: cùng khung, nhưng lấy `free_delta`, `paid_delta` của dòng DEBIT gốc (cùng `idempotency_key` và `reading_id`) rồi ghi dòng REFUND; `op_status`: `REFUNDED`, `ALREADY_REFUNDED`, `NOT_CHARGED`. Index unique `(user_id, idempotency_key)` cho DEBIT và REFUND, `(user_id, cycle_no)` cho GRANT và EXPIRE giữ cho hai request đồng thời không ghi trùng.
- Số token, độ dài chu kỳ, ngưỡng hoạt động, giá lấy từ `t3tarot.credit.*`, không viết cứng trong SQL.
- Thưởng token (`CreditWalletHotPathRepository.reward`, ghi dòng `REWARD` vào `free_balance`): cùng khung, thêm hai bước giữa quyết toán chu kỳ và ghi sổ: kiểm `idempotency_key` và `source_ref` đã có dòng `REWARD` chưa (`ALREADY_REWARDED` khi cùng khoá cùng `source_ref`, trả lại số tiền và `balance_after` của lần đầu; `IDEMPOTENCY_KEY_REUSED`; `ALREADY_CLAIMED`), rồi chốt trần ngày bằng `INSERT INTO reward_tally ... ON CONFLICT (user_id, tally_date) DO UPDATE SET earned_tokens = earned_tokens + :amount WHERE earned_tokens + :amount <= :limit RETURNING` (chỉ chạy khi có trần; không có dòng trả về thì `CAP_REACHED`, không ghi `REWARD`). Nhánh INSERT của upsert phải kèm điều kiện `:amount <= :limit`, nếu không dòng tally đầu tiên lọt trần. Trước câu này, `reward` giữ khoá dòng ví bằng `SELECT ... FOR UPDATE` ở một câu riêng trong cùng transaction: READ COMMITTED lấy snapshot theo câu lệnh nên `EXISTS` trên `credit_ledger` ở câu chính, nếu đứng trước khi giành khoá, không thấy dòng của request vừa commit. Người gọi rollback transaction của mình khi `CAP_REACHED`.

### Q3 — Hỏi tiếp: trừ lượt (đề xuất, chưa có code)

```sql
UPDATE reading
SET followup_count = followup_count + 1, updated_at = now()
WHERE id = :rid AND user_id = :uid AND status = 'COMPLETED' AND followup_count < question_limit
RETURNING followup_count;
```

Chặn trên là `question_limit` của reading (số câu hỏi người dùng đã trả trước, 1..3), không còn hằng 3; còn mở: `question_limit` hay `question_limit − 1` vì câu hỏi lúc trải đã nằm trong lượt trải. CHECK của `followup_count` chỉ còn `>= 0`. Câu hỏi tiếp đã trả trước nên không trừ token thêm.

Cùng transaction với `INSERT INTO followup (..., status = 'PENDING')`. Retry cùng `idempotency_key` vi phạm `UNIQUE (reading_id, idempotency_key)` làm rollback cả transaction, nên không tốn thêm lượt; xử lý lỗi này bằng cách trả lại câu trả lời đã có.

### Q4 — Hoàn lượt: đúng một lần

```sql
WITH failed AS (
    UPDATE followup
    SET status = 'FAILED', fail_reason = :reason, failed_at = now()
    WHERE id = :fid AND status = 'PENDING'
    RETURNING reading_id
)
UPDATE reading r
SET followup_count = r.followup_count - 1, updated_at = now()
FROM failed f
WHERE r.id = f.reading_id
RETURNING r.followup_count;
```

Dùng cho cả lỗi LLM lẫn sweeper (`fail_reason = 'STALE'`). Hoàn token của câu hỏi tiếp (nếu `followup.credit_cost` > 0) đi cùng transaction: đặt `credit_refunded_at` và ghi REFUND vào `credit_ledger` theo khung của Q2, chỉ khi followup vừa chuyển sang `FAILED`. Luồng này chưa nối vì chưa có LLM.

### Q5 — Chuyển trạng thái có điều kiện

```sql
UPDATE reading
SET status = 'INTERPRETING', interpret_attempts = interpret_attempts + 1, updated_at = now()
WHERE id = :rid AND user_id = :uid AND status IN ('DRAWN', 'FAILED') AND interpret_attempts < 2
RETURNING interpret_attempts;
```

### Q6 — Purge hằng ngày (idempotent, theo lô)

```sql
WITH due AS (
    SELECT id FROM reading
    WHERE content_purged_at IS NULL AND question_expires_at <= now()
    ORDER BY question_expires_at
    LIMIT 1000
    FOR UPDATE SKIP LOCKED
), del_fc AS (
    DELETE FROM followup_content fc USING followup f, due
    WHERE fc.followup_id = f.id AND f.reading_id = due.id
), del_rc AS (
    DELETE FROM reading_content rc USING due WHERE rc.reading_id = due.id
)
UPDATE reading r SET content_purged_at = now(), updated_at = now()
FROM due WHERE r.id = due.id;
```

### Q7 — Chiếm lease sinh luận giải (đề xuất, cần thêm cột)

Cần thêm `lease_owner varchar`, `lease_until timestamptz` vào `reading`.

```sql
UPDATE reading
SET status = 'INTERPRETING', lease_owner = :worker,
    lease_until = now() + interval '90 seconds',
    interpret_attempts = interpret_attempts + 1, updated_at = now()
WHERE id = :rid AND user_id = :uid AND interpret_attempts < 2
  AND (status = 'DRAWN'
       OR (status IN ('INTERPRETING', 'FAILED') AND lease_until < now()))
RETURNING id;
```

Hai tab cùng mở stream thì chỉ một bên chiếm được lease và gọi LLM; bên kia chỉ nghe. Khi 0 dòng mà reading chưa xong, nối vào luồng phát lại hoặc rơi về fallback KB.

### Sweeper

- Followup `PENDING` quá X phút → Q4 với `fail_reason = 'STALE'`.
- Reading `INTERPRETING` quá hạn lease → để Q7 tự chiếm lại, hoặc chuyển `FAILED`.
- Dùng ShedLock khi chạy từ 2 pod trở lên (chưa thêm vào pom).

## Mẫu code

```java
@Repository
class ReadingHotPathRepository {

    private final JdbcClient jdbcClient;

    ReadingHotPathRepository(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    boolean claimFollowup(UUID readingId, UUID userId) {
        return jdbcClient.sql("""
                UPDATE reading
                SET followup_count = followup_count + 1, updated_at = now()
                WHERE id = :readingId AND user_id = :userId
                  AND status = 'COMPLETED' AND followup_count < :limit
                """)
                .param("readingId", readingId)
                .param("userId", userId)
                .param("limit", FollowupPolicy.MAX_PER_READING)
                .update() == 1;
    }
}
```

## Mẫu test đồng thời

Mỗi câu lệnh nóng cần một test chạy song song thật trên Postgres (Testcontainers), mỗi request một connection.

```java
@Test
void onlyOneClaimSucceedsWhenFiveRequestsRaceAtCountTwo() throws Exception {
    int threads = 5;
    try (ExecutorService pool = Executors.newFixedThreadPool(threads)) {
        CountDownLatch ready = new CountDownLatch(threads);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<Boolean>> results = new ArrayList<>();
        for (int i = 0; i < threads; i++) {
            results.add(pool.submit(() -> {
                ready.countDown();
                start.await();
                return repository.claimFollowup(readingId, userId);
            }));
        }
        ready.await();
        start.countDown();
        long successes = 0;
        for (Future<Boolean> result : results) {
            if (result.get()) {
                successes++;
            }
        }
        assertThat(successes).isEqualTo(1);
    }
}
```

Kịch bản bắt buộc (theo spec): 20 request daily cùng user cùng ngày → 1 reading; N request trừ token cùng lúc khi số dư chỉ đủ k lượt → đúng k thành công, số dư không âm, sổ cái khớp số dư; cùng `idempotency_key` gửi lại → không trừ lần hai; hai request cùng chạm ví ở mốc chu kỳ mới → chỉ một GRANT và một EXPIRE; 5 câu hỏi tiếp ở giá trị biên của `followup_count` theo `question_limit` → 1 thành công; user B hỏi tiếp bài của user A → 0 dòng; 5 request hoàn lượt (và hoàn token) cho 1 followup hoặc 1 reading → hoàn đúng 1 lần; job purge chạy 2 lần → lần 2 không làm gì.
