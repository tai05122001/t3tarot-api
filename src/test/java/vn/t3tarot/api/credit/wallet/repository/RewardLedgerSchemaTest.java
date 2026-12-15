package vn.t3tarot.api.credit.wallet.repository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDate;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataAccessException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.DuplicateKeyException;
import vn.t3tarot.api.credit.RewardIntegrationTest;

class RewardLedgerSchemaTest extends RewardIntegrationTest {

    private UUID userId;

    @BeforeEach
    void createUserOnly() {
        userId = createUser();
    }

    private void insertLedger(String type, long freeDelta, long paidDelta, UUID key, String sourceRef) {
        jdbcClient.sql("""
                        INSERT INTO credit_ledger (user_id, entry_type, amount, free_delta, paid_delta, balance_after,
                                                   cycle_no, idempotency_key, source_ref)
                        VALUES (:userId, :type, CAST(:free AS bigint) + CAST(:paid AS bigint), CAST(:free AS bigint),
                                CAST(:paid AS bigint), 10, 1, CAST(:key AS uuid), CAST(:ref AS varchar))
                        """)
                .param("userId", userId)
                .param("type", type)
                .param("free", freeDelta)
                .param("paid", paidDelta)
                .param("key", key)
                .param("ref", sourceRef)
                .update();
    }

    private void insertReward(long freeDelta, long paidDelta, UUID key, String sourceRef) {
        insertLedger("REWARD", freeDelta, paidDelta, key, sourceRef);
    }

    @Nested
    class TheRewardEntryType {

        @Test
        void acceptsAWellFormedRewardRow() {
            insertReward(2, 0, UUID.randomUUID(), "daily:flip:2026-12-10");

            assertThat(countRewards(userId)).isEqualTo(1);
        }

        @Test
        void acceptsAPaidDeltaThatIsNotNegative() {
            insertReward(0, 3, UUID.randomUUID(), "bonus:streak:7");

            assertThat(countRewards(userId)).isEqualTo(1);
        }

        @Test
        void rejectsANegativeFreeDelta() {
            assertThatThrownBy(() -> insertReward(-2, 0, UUID.randomUUID(), "daily:flip:2026-12-10"))
                    .isInstanceOf(DataIntegrityViolationException.class);
        }

        @Test
        void rejectsANegativePaidDelta() {
            assertThatThrownBy(() -> insertReward(5, -1, UUID.randomUUID(), "daily:flip:2026-12-10"))
                    .isInstanceOf(DataIntegrityViolationException.class);
        }

        @Test
        void rejectsAZeroAmount() {
            assertThatThrownBy(() -> insertReward(0, 0, UUID.randomUUID(), "daily:flip:2026-12-10"))
                    .isInstanceOf(DataIntegrityViolationException.class);
        }

        @Test
        void rejectsARowWithoutAnIdempotencyKey() {
            assertThatThrownBy(() -> insertReward(2, 0, null, "daily:flip:2026-12-10"))
                    .isInstanceOf(DataIntegrityViolationException.class);
        }

        @Test
        void rejectsARowWithoutASourceRefOrWithABlankOne() {
            assertThatThrownBy(() -> insertReward(2, 0, UUID.randomUUID(), null))
                    .isInstanceOf(DataIntegrityViolationException.class);
            assertThatThrownBy(() -> insertReward(2, 0, UUID.randomUUID(), "  "))
                    .isInstanceOf(DataIntegrityViolationException.class);
        }

        @Test
        void rejectsASourceRefLongerThanSixtyFourCharacters() {
            assertThatThrownBy(() -> insertReward(2, 0, UUID.randomUUID(), "s".repeat(65)))
                    .isInstanceOf(DataIntegrityViolationException.class);
        }

        @Test
        void rejectsTheSameSourceTwiceForOneUserEvenWithAnotherKey() {
            insertReward(2, 0, UUID.randomUUID(), "daily:flip:2026-12-10");

            assertThatThrownBy(() -> insertReward(2, 0, UUID.randomUUID(), "daily:flip:2026-12-10"))
                    .isInstanceOf(DuplicateKeyException.class);
        }

        @Test
        void rejectsTheSameKeyTwiceForOneUserEvenWithAnotherSource() {
            UUID key = UUID.randomUUID();
            insertReward(2, 0, key, "daily:flip:2026-12-10");

            assertThatThrownBy(() -> insertReward(2, 0, key, "daily:read:2026-12-10"))
                    .isInstanceOf(DuplicateKeyException.class);
        }

        @Test
        void allowsTheSameSourceAndKeyForAnotherUser() {
            UUID key = UUID.randomUUID();
            insertReward(2, 0, key, "daily:flip:2026-12-10");
            userId = createUser();

            insertReward(2, 0, key, "daily:flip:2026-12-10");

            assertThat(countRewards(userId)).isEqualTo(1);
        }

        @Test
        void keepsRefusingARefundWithoutAKeyAndANegativeGrant() {
            assertThatThrownBy(() -> insertLedger("REFUND", 2, 0, null, null))
                    .isInstanceOf(DataIntegrityViolationException.class);
            assertThatThrownBy(() -> insertLedger("GRANT", -2, 0, null, null))
                    .isInstanceOf(DataIntegrityViolationException.class);
        }

        @Test
        void isAppendOnly() {
            insertReward(2, 0, UUID.randomUUID(), "daily:flip:2026-12-10");

            assertThatThrownBy(() -> jdbcClient
                            .sql("UPDATE credit_ledger SET amount = 3, free_delta = 3 WHERE user_id = :userId")
                            .param("userId", userId)
                            .update())
                    .isInstanceOf(DataAccessException.class);
            assertThatThrownBy(() -> jdbcClient
                            .sql("DELETE FROM credit_ledger WHERE user_id = :userId")
                            .param("userId", userId)
                            .update())
                    .isInstanceOf(DataAccessException.class);
            assertThat(countRewards(userId)).isEqualTo(1);
        }
    }

    @Nested
    class TheRewardTally {

        private static final LocalDate DAY = LocalDate.of(2026, 12, 10);

        @Test
        void storesOneRowPerUserAndDay() {
            setTally(userId, DAY, 2);
            setTally(userId, DAY.plusDays(1), 1);

            assertThatThrownBy(() -> setTally(userId, DAY, 3)).isInstanceOf(DuplicateKeyException.class);
            assertThat(tallyOf(userId, DAY)).contains(2L);
        }

        @Test
        void refusesANegativeTotal() {
            assertThatThrownBy(() -> setTally(userId, DAY, -1)).isInstanceOf(DataIntegrityViolationException.class);
        }

        @Test
        void refusesARowForAnUnknownUser() {
            assertThatThrownBy(() -> setTally(UUID.randomUUID(), DAY, 1))
                    .isInstanceOf(DataIntegrityViolationException.class);
        }
    }
}
