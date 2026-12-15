package vn.t3tarot.api.credit;

import java.time.LocalDate;
import java.util.Optional;
import java.util.UUID;

public abstract class RewardIntegrationTest extends CreditIntegrationTest {

    protected static final long CAP = 5;

    protected long ledgerTotal(UUID userId) {
        return scalar(Long.class, "SELECT COALESCE(sum(amount), 0) FROM credit_ledger WHERE user_id = ?", userId);
    }

    protected long lowestBalanceAfter(UUID userId) {
        return scalar(Long.class, "SELECT COALESCE(min(balance_after), 0) FROM credit_ledger WHERE user_id = ?", userId);
    }

    protected long lastBalanceAfter(UUID userId) {
        return scalar(
                Long.class,
                "SELECT balance_after FROM credit_ledger WHERE user_id = ? ORDER BY id DESC LIMIT 1",
                userId);
    }

    protected long balanceOf(UUID userId) {
        return freeBalanceOf(userId) + paidBalanceOf(userId);
    }

    protected Optional<Long> tallyOf(UUID userId, LocalDate date) {
        return jdbcClient.sql("SELECT earned_tokens FROM reward_tally WHERE user_id = :userId AND tally_date = :date")
                .param("userId", userId)
                .param("date", date)
                .query(Long.class)
                .optional();
    }

    protected void setTally(UUID userId, LocalDate date, long earnedTokens) {
        jdbcClient.sql("INSERT INTO reward_tally (user_id, tally_date, earned_tokens) VALUES (:userId, :date, :earned)")
                .param("userId", userId)
                .param("date", date)
                .param("earned", earnedTokens)
                .update();
    }

    protected long countRewards(UUID userId) {
        return countLedger(userId, "REWARD");
    }

    protected String sourceRefOfOnlyReward(UUID userId) {
        return scalar(
                String.class, "SELECT source_ref FROM credit_ledger WHERE user_id = ? AND entry_type = 'REWARD'", userId);
    }

    protected UUID keyOfOnlyReward(UUID userId) {
        return scalar(
                UUID.class,
                "SELECT idempotency_key FROM credit_ledger WHERE user_id = ? AND entry_type = 'REWARD'",
                userId);
    }

    protected int cycleOfLastReward(UUID userId) {
        return scalar(
                Integer.class,
                "SELECT cycle_no FROM credit_ledger WHERE user_id = ? AND entry_type = 'REWARD' ORDER BY id DESC LIMIT 1",
                userId);
    }
}
