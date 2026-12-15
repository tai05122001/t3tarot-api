package vn.t3tarot.api.credit.wallet.repository;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.core.simple.JdbcClient.StatementSpec;
import org.springframework.stereotype.Repository;
import vn.t3tarot.api.credit.RewardCap;
import vn.t3tarot.api.credit.wallet.entity.SettlementRules;
import vn.t3tarot.api.credit.wallet.entity.WalletOperation;
import vn.t3tarot.api.credit.wallet.entity.WalletReward;
import vn.t3tarot.api.credit.wallet.enumeration.WalletOperationStatus;

@Repository
@RequiredArgsConstructor
public class CreditWalletHotPathRepository {

    private static final String ACTIVE_USER_ONLY = "AND u.status = 'ACTIVE'";
    private static final String ANY_USER = "";

    private static final String CREATE_IF_ABSENT = """
            WITH created AS (
                INSERT INTO credit_wallet (user_id, free_balance, paid_balance, cycle_no, cycle_start,
                                           granted_through, created_at, updated_at)
                SELECT u.id, CAST(:grantTokens AS bigint), 0, 1, a.anchor_date, a.anchor_date,
                       CAST(:now AS timestamptz), CAST(:now AS timestamptz)
                FROM app_user u
                CROSS JOIN LATERAL (
                    SELECT CAST(u.created_at AT TIME ZONE CAST(:zone AS text) AS date) AS anchor_date) a
                WHERE u.id = :userId AND u.status = 'ACTIVE'
                ON CONFLICT (user_id) DO NOTHING
                RETURNING user_id, free_balance, cycle_no
            )
            INSERT INTO credit_ledger (user_id, entry_type, amount, free_delta, paid_delta, balance_after,
                                       cycle_no, occurred_at)
            SELECT c.user_id, 'GRANT', c.free_balance, c.free_balance, 0, c.free_balance, c.cycle_no,
                   CAST(:now AS timestamptz)
            FROM created c
            """;

    private static final String SETTLEMENT_CTES = """
            old AS MATERIALIZED (
                SELECT w.user_id, w.free_balance, w.paid_balance, w.cycle_no, w.cycle_start
                FROM credit_wallet w
                WHERE w.user_id = :userId
                FOR UPDATE
            ),
            anchor AS (
                SELECT CAST(u.created_at AT TIME ZONE CAST(:zone AS text) AS date) AS anchor_date
                FROM app_user u
                WHERE u.id = :userId %s
            ),
            target AS (
                SELECT 1 + elapsed.days / CAST(:cycleDays AS integer) AS cycle_no,
                       a.anchor_date + (elapsed.days / CAST(:cycleDays AS integer)) * CAST(:cycleDays AS integer)
                           AS cycle_start
                FROM anchor a
                CROSS JOIN LATERAL (SELECT GREATEST(CAST(:today AS date) - a.anchor_date, 0) AS days) elapsed
            ),
            base AS (
                SELECT o.user_id, o.free_balance, o.paid_balance, o.cycle_no AS old_cycle_no,
                       CASE WHEN o.cycle_no < t.cycle_no THEN t.cycle_no ELSE o.cycle_no END AS cycle_no,
                       CASE WHEN o.cycle_no < t.cycle_no THEN t.cycle_start ELSE o.cycle_start END AS cycle_start,
                       (o.cycle_no < t.cycle_no) AS is_rolled,
                       EXISTS (SELECT 1 FROM user_daily_activity d
                               WHERE d.user_id = o.user_id
                                 AND d.activity_date < t.cycle_start
                                 AND d.activity_date >= t.cycle_start - CAST(:maxInactiveDays AS integer))
                           AS is_eligible
                FROM old o
                CROSS JOIN target t
            ),
            settled AS (
                SELECT b.user_id, b.free_balance, b.paid_balance, b.old_cycle_no, b.cycle_no, b.cycle_start,
                       b.is_rolled,
                       CASE WHEN b.is_rolled THEN b.free_balance ELSE 0 END AS expired_amount,
                       CASE WHEN b.is_rolled AND b.is_eligible THEN CAST(:grantTokens AS bigint) ELSE 0 END
                           AS granted_amount
                FROM base b
            ),
            """;

    private static final String SETTLE_PLAN = """
            plan AS (
                SELECT s.user_id, s.old_cycle_no, s.cycle_no, s.cycle_start, s.is_rolled,
                       s.expired_amount, s.granted_amount,
                       s.free_balance - s.expired_amount + s.granted_amount AS settled_free,
                       s.paid_balance,
                       CAST(0 AS bigint) AS op_free_delta, CAST(0 AS bigint) AS op_paid_delta,
                       FALSE AS has_op, CAST(NULL AS varchar) AS op_type, CAST(NULL AS uuid) AS op_reading_id,
                       CAST(NULL AS uuid) AS op_key, CAST(NULL AS varchar) AS op_price_version,
                       CAST(NULL AS varchar) AS op_source_ref, 'SETTLED' AS op_status
                FROM settled s
            ),
            """;

    private static final String CHARGE_PLAN = """
            debit_seen AS (
                SELECT EXISTS (SELECT 1 FROM credit_ledger l
                               WHERE l.user_id = :userId AND l.entry_type = 'DEBIT'
                                 AND l.idempotency_key = :idempotencyKey) AS is_seen
            ),
            priced AS (
                SELECT s.user_id, s.old_cycle_no, s.cycle_no, s.cycle_start, s.is_rolled,
                       s.expired_amount, s.granted_amount,
                       s.free_balance - s.expired_amount + s.granted_amount AS settled_free,
                       s.paid_balance, x.is_seen
                FROM settled s
                CROSS JOIN debit_seen x
            ),
            decided AS (
                SELECT p.user_id, p.old_cycle_no, p.cycle_no, p.cycle_start, p.is_rolled,
                       p.expired_amount, p.granted_amount, p.settled_free, p.paid_balance, p.is_seen,
                       (NOT p.is_seen AND p.settled_free + p.paid_balance >= CAST(:cost AS bigint)) AS is_debited
                FROM priced p
            ),
            plan AS (
                SELECT d.user_id, d.old_cycle_no, d.cycle_no, d.cycle_start, d.is_rolled,
                       d.expired_amount, d.granted_amount, d.settled_free, d.paid_balance,
                       CASE WHEN d.is_debited THEN -LEAST(d.settled_free, CAST(:cost AS bigint)) ELSE 0 END
                           AS op_free_delta,
                       CASE WHEN d.is_debited
                            THEN -(CAST(:cost AS bigint) - LEAST(d.settled_free, CAST(:cost AS bigint)))
                            ELSE 0 END AS op_paid_delta,
                       d.is_debited AS has_op, 'DEBIT' AS op_type,
                       CAST(:readingId AS uuid) AS op_reading_id, CAST(:idempotencyKey AS uuid) AS op_key,
                       CAST(:priceVersion AS varchar) AS op_price_version,
                       CAST(NULL AS varchar) AS op_source_ref,
                       CASE WHEN d.is_seen THEN 'ALREADY_CHARGED'
                            WHEN d.is_debited THEN 'CHARGED'
                            ELSE 'INSUFFICIENT_BALANCE' END AS op_status
                FROM decided d
            ),
            """;

    private static final String REFUND_PLAN = """
            original AS (
                SELECT l.free_delta, l.paid_delta, l.price_version
                FROM credit_ledger l
                WHERE l.user_id = :userId AND l.entry_type = 'DEBIT'
                  AND l.idempotency_key = :idempotencyKey AND l.reading_id = :readingId
            ),
            refund_seen AS (
                SELECT EXISTS (SELECT 1 FROM credit_ledger r
                               WHERE r.user_id = :userId AND r.entry_type = 'REFUND'
                                 AND r.idempotency_key = :idempotencyKey) AS is_seen
            ),
            priced AS (
                SELECT s.user_id, s.old_cycle_no, s.cycle_no, s.cycle_start, s.is_rolled,
                       s.expired_amount, s.granted_amount,
                       s.free_balance - s.expired_amount + s.granted_amount AS settled_free,
                       s.paid_balance, x.is_seen,
                       o.free_delta AS debit_free_delta, o.paid_delta AS debit_paid_delta,
                       o.price_version AS debit_price_version, (o.free_delta IS NOT NULL) AS has_debit
                FROM settled s
                CROSS JOIN refund_seen x
                LEFT JOIN original o ON TRUE
            ),
            plan AS (
                SELECT p.user_id, p.old_cycle_no, p.cycle_no, p.cycle_start, p.is_rolled,
                       p.expired_amount, p.granted_amount, p.settled_free, p.paid_balance,
                       CASE WHEN p.has_debit AND NOT p.is_seen THEN -p.debit_free_delta ELSE 0 END AS op_free_delta,
                       CASE WHEN p.has_debit AND NOT p.is_seen THEN -p.debit_paid_delta ELSE 0 END AS op_paid_delta,
                       (p.has_debit AND NOT p.is_seen) AS has_op, 'REFUND' AS op_type,
                       CAST(:readingId AS uuid) AS op_reading_id, CAST(:idempotencyKey AS uuid) AS op_key,
                       p.debit_price_version AS op_price_version,
                       CAST(NULL AS varchar) AS op_source_ref,
                       CASE WHEN NOT p.has_debit THEN 'NOT_CHARGED'
                            WHEN p.is_seen THEN 'ALREADY_REFUNDED'
                            ELSE 'REFUNDED' END AS op_status
                FROM priced p
            ),
            """;

    private static final String REWARD_PLAN = """
            reward_by_key AS (
                SELECT l.source_ref, l.amount, l.balance_after
                FROM credit_ledger l
                WHERE l.user_id = :userId AND l.entry_type = 'REWARD'
                  AND l.idempotency_key = :idempotencyKey
            ),
            reward_by_source AS (
                SELECT EXISTS (SELECT 1 FROM credit_ledger l
                               WHERE l.user_id = :userId AND l.entry_type = 'REWARD'
                                 AND l.source_ref = :sourceRef) AS is_seen
            ),
            priced AS (
                SELECT s.user_id, s.old_cycle_no, s.cycle_no, s.cycle_start, s.is_rolled,
                       s.expired_amount, s.granted_amount,
                       s.free_balance - s.expired_amount + s.granted_amount AS settled_free,
                       s.paid_balance,
                       (k.amount IS NOT NULL) AS key_seen,
                       COALESCE(k.source_ref = CAST(:sourceRef AS varchar), FALSE) AS key_same_source,
                       x.is_seen AS source_seen,
                       (k.amount IS NULL AND NOT x.is_seen) AS is_new,
                       COALESCE(k.amount, 0) AS prior_amount,
                       COALESCE(k.balance_after, 0) AS prior_balance
                FROM settled s
                CROSS JOIN reward_by_source x
                LEFT JOIN reward_by_key k ON TRUE
            ),
            cap_applied AS (
                INSERT INTO reward_tally (user_id, tally_date, earned_tokens)
                SELECT p.user_id, CAST(:capDate AS date), CAST(:amount AS bigint)
                FROM priced p
                WHERE p.is_new AND CAST(:capEnabled AS boolean)
                  AND CAST(:amount AS bigint) <= CAST(:capLimit AS bigint)
                ON CONFLICT (user_id, tally_date) DO UPDATE
                    SET earned_tokens = reward_tally.earned_tokens + CAST(:amount AS bigint)
                    WHERE reward_tally.earned_tokens + CAST(:amount AS bigint) <= CAST(:capLimit AS bigint)
                RETURNING earned_tokens
            ),
            cap_result AS (
                SELECT (NOT CAST(:capEnabled AS boolean) OR EXISTS (SELECT 1 FROM cap_applied)) AS is_within
            ),
            decided AS (
                SELECT p.user_id, p.old_cycle_no, p.cycle_no, p.cycle_start, p.is_rolled,
                       p.expired_amount, p.granted_amount, p.settled_free, p.paid_balance,
                       p.key_seen, p.key_same_source, p.source_seen, p.prior_amount, p.prior_balance,
                       (p.is_new AND c.is_within) AS is_rewarded
                FROM priced p
                CROSS JOIN cap_result c
            ),
            plan AS (
                SELECT d.user_id, d.old_cycle_no, d.cycle_no, d.cycle_start, d.is_rolled,
                       d.expired_amount, d.granted_amount, d.settled_free, d.paid_balance,
                       CASE WHEN d.is_rewarded THEN CAST(:amount AS bigint) ELSE 0 END AS op_free_delta,
                       CAST(0 AS bigint) AS op_paid_delta,
                       d.is_rewarded AS has_op, 'REWARD' AS op_type, CAST(NULL AS uuid) AS op_reading_id,
                       CAST(:idempotencyKey AS uuid) AS op_key, CAST(NULL AS varchar) AS op_price_version,
                       CAST(:sourceRef AS varchar) AS op_source_ref,
                       CASE WHEN d.key_seen AND d.key_same_source THEN 'ALREADY_REWARDED'
                            WHEN d.key_seen THEN 'IDEMPOTENCY_KEY_REUSED'
                            WHEN d.source_seen THEN 'ALREADY_CLAIMED'
                            WHEN NOT d.is_rewarded THEN 'CAP_REACHED'
                            ELSE 'REWARDED' END AS op_status,
                       CASE WHEN d.is_rewarded THEN CAST(:amount AS bigint)
                            WHEN d.key_seen AND d.key_same_source THEN d.prior_amount
                            ELSE 0 END AS rewarded_amount,
                       CASE WHEN d.is_rewarded THEN d.settled_free + CAST(:amount AS bigint) + d.paid_balance
                            WHEN d.key_seen AND d.key_same_source THEN d.prior_balance
                            ELSE d.settled_free + d.paid_balance END AS balance_after
                FROM decided d
            ),
            """;

    private static final String WRITE_CTES = """
            upd AS (
                UPDATE credit_wallet w
                SET free_balance = p.settled_free + p.op_free_delta,
                    paid_balance = p.paid_balance + p.op_paid_delta,
                    cycle_no = p.cycle_no,
                    cycle_start = p.cycle_start,
                    granted_through = CASE WHEN p.granted_amount > 0 THEN p.cycle_start ELSE w.granted_through END,
                    updated_at = CAST(:now AS timestamptz)
                FROM plan p
                WHERE w.user_id = p.user_id AND (p.is_rolled OR p.has_op)
                RETURNING w.user_id
            ),
            entries AS (
                SELECT 1 AS seq, 'EXPIRE' AS entry_type, -p.expired_amount AS free_delta,
                       CAST(0 AS bigint) AS paid_delta, p.paid_balance AS balance_after,
                       p.old_cycle_no AS cycle_no, CAST(NULL AS uuid) AS reading_id,
                       CAST(NULL AS uuid) AS idempotency_key, CAST(NULL AS varchar) AS price_version,
                       CAST(NULL AS varchar) AS source_ref
                FROM plan p
                WHERE p.expired_amount > 0
                UNION ALL
                SELECT 2, 'GRANT', p.granted_amount, CAST(0 AS bigint), p.paid_balance + p.granted_amount,
                       p.cycle_no, CAST(NULL AS uuid), CAST(NULL AS uuid), CAST(NULL AS varchar),
                       CAST(NULL AS varchar)
                FROM plan p
                WHERE p.granted_amount > 0
                UNION ALL
                SELECT 3, p.op_type, p.op_free_delta, p.op_paid_delta,
                       p.settled_free + p.op_free_delta + p.paid_balance + p.op_paid_delta,
                       p.cycle_no, p.op_reading_id, p.op_key, p.op_price_version, p.op_source_ref
                FROM plan p
                WHERE p.has_op
            ),
            written AS (
                INSERT INTO credit_ledger (user_id, entry_type, amount, free_delta, paid_delta, balance_after,
                                           cycle_no, reading_id, idempotency_key, price_version, source_ref,
                                           occurred_at)
                SELECT CAST(:userId AS uuid), e.entry_type, e.free_delta + e.paid_delta, e.free_delta,
                       e.paid_delta, e.balance_after, e.cycle_no, e.reading_id, e.idempotency_key,
                       e.price_version, e.source_ref, CAST(:now AS timestamptz)
                FROM entries e
                ORDER BY e.seq
                RETURNING id
            )
            """;

    private static final String RETURN_BALANCES = """
            SELECT p.op_status, p.settled_free + p.op_free_delta AS free_balance,
                   p.paid_balance + p.op_paid_delta AS paid_balance, p.cycle_no, p.cycle_start
            FROM plan p
            """;

    private static final String RETURN_REWARD = """
            SELECT p.op_status, p.rewarded_amount, p.balance_after
            FROM plan p
            """;

    private static final String LOCK_WALLET = "SELECT 1 FROM credit_wallet WHERE user_id = :userId FOR UPDATE";

    private static final String SETTLE = "WITH "
            + SETTLEMENT_CTES.formatted(ACTIVE_USER_ONLY) + SETTLE_PLAN + WRITE_CTES + RETURN_BALANCES;

    private static final String CHARGE = "WITH "
            + SETTLEMENT_CTES.formatted(ACTIVE_USER_ONLY) + CHARGE_PLAN + WRITE_CTES + RETURN_BALANCES;

    private static final String REFUND = "WITH "
            + SETTLEMENT_CTES.formatted(ANY_USER) + REFUND_PLAN + WRITE_CTES + RETURN_BALANCES;

    private static final String REWARD = "WITH "
            + SETTLEMENT_CTES.formatted(ACTIVE_USER_ONLY) + REWARD_PLAN + WRITE_CTES + RETURN_REWARD;

    private final JdbcClient jdbcClient;

    public boolean createIfAbsent(UUID userId, SettlementRules rules) {
        return jdbcClient.sql(CREATE_IF_ABSENT)
                .param("userId", userId)
                .param("grantTokens", rules.grantTokens())
                .param("zone", rules.zoneId())
                .param("now", utc(rules))
                .update() == 1;
    }

    public Optional<WalletOperation> settle(UUID userId, SettlementRules rules) {
        return run(bind(jdbcClient.sql(SETTLE), userId, rules));
    }

    public Optional<WalletOperation> charge(
            UUID userId, long cost, UUID idempotencyKey, UUID readingId, String priceVersion, SettlementRules rules) {
        StatementSpec statement = bind(jdbcClient.sql(CHARGE), userId, rules)
                .param("cost", cost)
                .param("idempotencyKey", idempotencyKey)
                .param("readingId", readingId)
                .param("priceVersion", priceVersion);
        return run(statement);
    }

    public Optional<WalletOperation> refund(
            UUID userId, UUID readingId, UUID idempotencyKey, SettlementRules rules) {
        StatementSpec statement = bind(jdbcClient.sql(REFUND), userId, rules)
                .param("idempotencyKey", idempotencyKey)
                .param("readingId", readingId);
        return run(statement);
    }

    public Optional<WalletReward> reward(
            UUID userId,
            long amount,
            String sourceRef,
            UUID idempotencyKey,
            RewardCap cap,
            SettlementRules rules) {
        if (!lockWallet(userId)) {
            return Optional.empty();
        }
        StatementSpec statement = bind(jdbcClient.sql(REWARD), userId, rules)
                .param("amount", amount)
                .param("sourceRef", sourceRef)
                .param("idempotencyKey", idempotencyKey)
                .param("capEnabled", cap.applies())
                .param("capLimit", cap.limit())
                .param("capDate", cap.applies() ? cap.date() : rules.today());
        return statement
                .query((rs, rowNum) -> new WalletReward(
                        WalletOperationStatus.valueOf(rs.getString("op_status")),
                        rs.getLong("rewarded_amount"),
                        rs.getLong("balance_after")))
                .optional();
    }

    private boolean lockWallet(UUID userId) {
        return jdbcClient.sql(LOCK_WALLET)
                .param("userId", userId)
                .query(Integer.class)
                .optional()
                .isPresent();
    }

    private static StatementSpec bind(StatementSpec statement, UUID userId, SettlementRules rules) {
        return statement
                .param("userId", userId)
                .param("zone", rules.zoneId())
                .param("today", rules.today())
                .param("now", utc(rules))
                .param("cycleDays", rules.cycleDays())
                .param("grantTokens", rules.grantTokens())
                .param("maxInactiveDays", rules.maxInactiveDays());
    }

    private static Optional<WalletOperation> run(StatementSpec statement) {
        return statement
                .query((rs, rowNum) -> new WalletOperation(
                        WalletOperationStatus.valueOf(rs.getString("op_status")),
                        rs.getLong("free_balance"),
                        rs.getLong("paid_balance"),
                        rs.getInt("cycle_no"),
                        rs.getObject("cycle_start", LocalDate.class)))
                .optional();
    }

    private static OffsetDateTime utc(SettlementRules rules) {
        return OffsetDateTime.ofInstant(rules.now(), ZoneOffset.UTC);
    }
}
