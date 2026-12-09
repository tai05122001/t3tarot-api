package vn.t3tarot.api.credit;

import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import vn.t3tarot.api.ApiIntegrationTest;
import vn.t3tarot.api.common.time.VietnamClock;
import vn.t3tarot.api.credit.wallet.entity.SettlementRules;
import vn.t3tarot.api.reading.ReadingFixtures;

public abstract class CreditIntegrationTest extends ApiIntegrationTest {

    protected static final LocalDate DAY_1 = LocalDate.of(2026, 11, 1);
    protected static final Instant REGISTERED_ON_DAY_1 = Instant.parse("2026-11-01T03:00:00Z");
    protected static final int GRANT = 50;

    public record LedgerRow(String type, long amount, long freeDelta, long paidDelta, long balanceAfter, int cycleNo) {
    }

    protected static LocalDate day(int dayNumber) {
        return DAY_1.plusDays(dayNumber - 1L);
    }

    protected static Instant noonOf(LocalDate vietnamDate) {
        return vietnamDate.atTime(12, 0).atZone(VietnamClock.ZONE).toInstant();
    }

    protected static SettlementRules rulesOn(LocalDate vietnamDate) {
        return new SettlementRules(vietnamDate, noonOf(vietnamDate), VietnamClock.ZONE.getId(), 7, GRANT, 7);
    }

    protected UUID createUserRegisteredAt(Instant registeredAt) {
        UUID userId = createUser();
        jdbcClient.sql("UPDATE app_user SET created_at = :createdAt WHERE id = :id")
                .param("createdAt", OffsetDateTime.ofInstant(registeredAt, ZoneOffset.UTC))
                .param("id", userId)
                .update();
        return userId;
    }

    protected void recordActivity(UUID userId, LocalDate... dates) {
        for (LocalDate date : dates) {
            jdbcClient.sql("INSERT INTO user_daily_activity (user_id, activity_date) VALUES (:userId, :date)")
                    .param("userId", userId)
                    .param("date", date)
                    .update();
        }
    }

    protected UUID createReadingOf(UUID userId, LocalDate drawDate) {
        ReadingFixtures fixtures = new ReadingFixtures(jdbcClient, ensureActiveContent());
        Instant createdAt = noonOf(drawDate);
        return fixtures.daily(userId, drawDate, createdAt, createdAt.plusSeconds(7 * 86_400L), 0, false);
    }

    protected void setBalances(UUID userId, long freeBalance, long paidBalance) {
        jdbcClient.sql("UPDATE credit_wallet SET free_balance = :free, paid_balance = :paid WHERE user_id = :userId")
                .param("free", freeBalance)
                .param("paid", paidBalance)
                .param("userId", userId)
                .update();
    }

    protected long freeBalanceOf(UUID userId) {
        return scalar(Long.class, "SELECT free_balance FROM credit_wallet WHERE user_id = ?", userId);
    }

    protected long paidBalanceOf(UUID userId) {
        return scalar(Long.class, "SELECT paid_balance FROM credit_wallet WHERE user_id = ?", userId);
    }

    protected int cycleNoOf(UUID userId) {
        return scalar(Integer.class, "SELECT cycle_no FROM credit_wallet WHERE user_id = ?", userId);
    }

    protected long countLedger(UUID userId, String type) {
        return scalar(
                Long.class, "SELECT count(*) FROM credit_ledger WHERE user_id = ? AND entry_type = ?", userId, type);
    }

    protected List<LedgerRow> ledgerOf(UUID userId) {
        return jdbcClient.sql("""
                        SELECT entry_type, amount, free_delta, paid_delta, balance_after, cycle_no
                        FROM credit_ledger WHERE user_id = :userId ORDER BY id
                        """)
                .param("userId", userId)
                .query((rs, rowNum) -> new LedgerRow(
                        rs.getString("entry_type"),
                        rs.getLong("amount"),
                        rs.getLong("free_delta"),
                        rs.getLong("paid_delta"),
                        rs.getLong("balance_after"),
                        rs.getInt("cycle_no")))
                .list();
    }
}
