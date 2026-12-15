package vn.t3tarot.api.credit.wallet.repository;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import vn.t3tarot.api.credit.RewardCap;
import vn.t3tarot.api.credit.RewardIntegrationTest;
import vn.t3tarot.api.credit.wallet.entity.WalletReward;
import vn.t3tarot.api.credit.wallet.enumeration.WalletOperationStatus;

class CreditWalletHotPathRewardTest extends RewardIntegrationTest {

    private static final String SOURCE = "daily:flip:2026-11-01";

    @Autowired
    private CreditWalletHotPathRepository wallets;

    private UUID userId;

    @BeforeEach
    void registerOnDayOneWithAWallet() {
        userId = createUserRegisteredAt(REGISTERED_ON_DAY_1);
        assertThat(wallets.createIfAbsent(userId, rulesOn(day(1)))).isTrue();
    }

    private WalletReward rewardOnDay(int dayNumber, long amount, String sourceRef, UUID key, RewardCap cap) {
        return wallets.reward(userId, amount, sourceRef, key, cap, rulesOn(day(dayNumber))).orElseThrow();
    }

    private WalletReward uncapped(long amount, String sourceRef, UUID key) {
        return rewardOnDay(1, amount, sourceRef, key, RewardCap.none());
    }

    private static List<String> typesOf(List<LedgerRow> rows) {
        return rows.stream().map(LedgerRow::type).toList();
    }

    @Nested
    class Rewarding {

        @Test
        void addsTheAmountToTheFreeBalanceAndWritesOneRewardRow() {
            UUID key = UUID.randomUUID();

            WalletReward reward = uncapped(2, SOURCE, key);

            assertThat(reward).isEqualTo(new WalletReward(WalletOperationStatus.REWARDED, 2, GRANT + 2));
            assertThat(freeBalanceOf(userId)).isEqualTo(GRANT + 2);
            assertThat(paidBalanceOf(userId)).isZero();
            assertThat(ledgerOf(userId))
                    .containsExactly(
                            new LedgerRow("GRANT", GRANT, GRANT, 0, GRANT, 1),
                            new LedgerRow("REWARD", 2, 2, 0, GRANT + 2, 1));
            assertThat(sourceRefOfOnlyReward(userId)).isEqualTo(SOURCE);
            assertThat(keyOfOnlyReward(userId)).isEqualTo(key);
        }

        @Test
        void keepsThePaidBalanceUntouchedAndReportsTheTotalBalanceAfter() {
            setBalances(userId, 12, 7);

            WalletReward reward = uncapped(2, SOURCE, UUID.randomUUID());

            assertThat(reward.balanceAfter()).isEqualTo(21);
            assertThat(freeBalanceOf(userId)).isEqualTo(14);
            assertThat(paidBalanceOf(userId)).isEqualTo(7);
        }

        @Test
        void letsAnotherUserEarnTheSameSource() {
            uncapped(2, SOURCE, UUID.randomUUID());
            UUID other = createUserRegisteredAt(REGISTERED_ON_DAY_1);
            wallets.createIfAbsent(other, rulesOn(day(1)));

            WalletReward reward = wallets.reward(other, 2, SOURCE, UUID.randomUUID(), RewardCap.none(), rulesOn(day(1)))
                    .orElseThrow();

            assertThat(reward.status()).isEqualTo(WalletOperationStatus.REWARDED);
            assertThat(countRewards(other)).isEqualTo(1);
        }

        @Test
        void answersNothingWhenTheWalletDoesNotExist() {
            UUID withoutWallet = createUserRegisteredAt(REGISTERED_ON_DAY_1);

            assertThat(wallets.reward(withoutWallet, 2, SOURCE, UUID.randomUUID(), RewardCap.none(), rulesOn(day(1))))
                    .isEmpty();
            assertThat(countRewards(withoutWallet)).isZero();
        }

        @Test
        void answersNothingForAnAccountThatIsNotActive() {
            jdbcClient.sql("UPDATE app_user SET status = 'LOCKED' WHERE id = :id").param("id", userId).update();

            assertThat(wallets.reward(userId, 2, SOURCE, UUID.randomUUID(), RewardCap.none(), rulesOn(day(1))))
                    .isEmpty();
            assertThat(countRewards(userId)).isZero();
            assertThat(freeBalanceOf(userId)).isEqualTo(GRANT);
        }
    }

    @Nested
    class Replaying {

        @Test
        void sameKeyAndSameSourceAnswersTheOldResultWithoutPayingTwice() {
            UUID key = UUID.randomUUID();
            uncapped(2, SOURCE, key);
            uncapped(1, "daily:read:2026-11-01", UUID.randomUUID());

            WalletReward replay = uncapped(2, SOURCE, key);

            assertThat(replay).isEqualTo(new WalletReward(WalletOperationStatus.ALREADY_REWARDED, 2, GRANT + 2));
            assertThat(countRewards(userId)).isEqualTo(2);
            assertThat(freeBalanceOf(userId)).isEqualTo(GRANT + 3);
        }

        @Test
        void sameSourceWithAnotherKeyIsAlreadyClaimed() {
            uncapped(2, SOURCE, UUID.randomUUID());

            WalletReward second = uncapped(2, SOURCE, UUID.randomUUID());

            assertThat(second).isEqualTo(new WalletReward(WalletOperationStatus.ALREADY_CLAIMED, 0, GRANT + 2));
            assertThat(countRewards(userId)).isEqualTo(1);
            assertThat(freeBalanceOf(userId)).isEqualTo(GRANT + 2);
        }

        @Test
        void sameKeyWithAnotherSourceIsKeyReused() {
            UUID key = UUID.randomUUID();
            uncapped(2, SOURCE, key);

            WalletReward second = uncapped(2, "daily:read:2026-11-01", key);

            assertThat(second).isEqualTo(new WalletReward(WalletOperationStatus.IDEMPOTENCY_KEY_REUSED, 0, GRANT + 2));
            assertThat(countRewards(userId)).isEqualTo(1);
            assertThat(freeBalanceOf(userId)).isEqualTo(GRANT + 2);
        }

        @Test
        void keyReusedWinsOverAlreadyClaimedWhenBothTheKeyAndTheSourceExist() {
            UUID firstKey = UUID.randomUUID();
            uncapped(2, SOURCE, firstKey);
            uncapped(1, "daily:read:2026-11-01", UUID.randomUUID());

            WalletReward reused = uncapped(1, "daily:read:2026-11-01", firstKey);

            assertThat(reused.status()).isEqualTo(WalletOperationStatus.IDEMPOTENCY_KEY_REUSED);
        }

        @Test
        void aReplayDoesNotTouchTheTally() {
            UUID key = UUID.randomUUID();
            RewardCap cap = RewardCap.of(day(1), CAP);
            rewardOnDay(1, 2, SOURCE, key, cap);

            rewardOnDay(1, 2, SOURCE, key, cap);
            rewardOnDay(1, 2, SOURCE, UUID.randomUUID(), cap);

            assertThat(tallyOf(userId, day(1))).contains(2L);
        }

        @Test
        void aReplayStillAnswersRewardedAfterTheCapIsExhausted() {
            UUID key = UUID.randomUUID();
            RewardCap cap = RewardCap.of(day(1), CAP);
            rewardOnDay(1, CAP, SOURCE, key, cap);

            WalletReward replay = rewardOnDay(1, CAP, SOURCE, key, cap);

            assertThat(replay).isEqualTo(new WalletReward(WalletOperationStatus.ALREADY_REWARDED, CAP, GRANT + CAP));
            assertThat(tallyOf(userId, day(1))).contains(CAP);
        }
    }

    @Nested
    class TheDailyCap {

        @Test
        void allowsARewardThatBringsTheTallyExactlyToTheCap() {
            WalletReward reward = rewardOnDay(1, CAP, SOURCE, UUID.randomUUID(), RewardCap.of(day(1), CAP));

            assertThat(reward.status()).isEqualTo(WalletOperationStatus.REWARDED);
            assertThat(tallyOf(userId, day(1))).contains(CAP);
        }

        @Test
        void allowsSeveralRewardsThatAddUpToExactlyTheCapThenRefusesTheNext() {
            RewardCap cap = RewardCap.of(day(1), CAP);
            rewardOnDay(1, 2, "daily:flip:2026-11-01", UUID.randomUUID(), cap);
            rewardOnDay(1, 2, "daily:read:2026-11-01", UUID.randomUUID(), cap);
            WalletReward last = rewardOnDay(1, 1, "daily:share:2026-11-01", UUID.randomUUID(), cap);
            WalletReward over = rewardOnDay(1, 1, "daily:extra:2026-11-01", UUID.randomUUID(), cap);

            assertThat(last.status()).isEqualTo(WalletOperationStatus.REWARDED);
            assertThat(over).isEqualTo(new WalletReward(WalletOperationStatus.CAP_REACHED, 0, GRANT + CAP));
            assertThat(tallyOf(userId, day(1))).contains(CAP);
            assertThat(countRewards(userId)).isEqualTo(3);
            assertThat(freeBalanceOf(userId)).isEqualTo(GRANT + CAP);
        }

        @Test
        void refusesARewardThatWouldGoOneTokenOverTheCapAndLeavesNoTrace() {
            RewardCap cap = RewardCap.of(day(1), CAP);
            rewardOnDay(1, 4, "daily:flip:2026-11-01", UUID.randomUUID(), cap);
            int ledgerRows = ledgerOf(userId).size();

            WalletReward over = rewardOnDay(1, 2, "daily:read:2026-11-01", UUID.randomUUID(), cap);

            assertThat(over.status()).isEqualTo(WalletOperationStatus.CAP_REACHED);
            assertThat(over.rewardedAmount()).isZero();
            assertThat(tallyOf(userId, day(1))).contains(4L);
            assertThat(ledgerOf(userId)).hasSize(ledgerRows);
            assertThat(freeBalanceOf(userId)).isEqualTo(GRANT + 4);
        }

        @Test
        void refusesARewardLargerThanTheWholeCapWithoutCreatingATallyRow() {
            WalletReward over = rewardOnDay(1, CAP + 1, SOURCE, UUID.randomUUID(), RewardCap.of(day(1), CAP));

            assertThat(over.status()).isEqualTo(WalletOperationStatus.CAP_REACHED);
            assertThat(tallyOf(userId, day(1))).isEmpty();
            assertThat(countRewards(userId)).isZero();
            assertThat(freeBalanceOf(userId)).isEqualTo(GRANT);
        }

        @Test
        void aRefusedRewardDoesNotConsumeTheKeyNorTheSource() {
            UUID key = UUID.randomUUID();
            setTally(userId, day(1), CAP);
            assertThat(rewardOnDay(1, 1, SOURCE, key, RewardCap.of(day(1), CAP)).status())
                    .isEqualTo(WalletOperationStatus.CAP_REACHED);

            WalletReward retried = rewardOnDay(1, 1, SOURCE, key, RewardCap.of(day(2), CAP));

            assertThat(retried.status()).isEqualTo(WalletOperationStatus.REWARDED);
            assertThat(tallyOf(userId, day(2))).contains(1L);
        }

        @Test
        void keepsOneTallyPerDay() {
            rewardOnDay(1, CAP, "daily:flip:2026-11-01", UUID.randomUUID(), RewardCap.of(day(1), CAP));

            WalletReward nextDay = rewardOnDay(1, 2, "daily:flip:2026-11-02", UUID.randomUUID(), RewardCap.of(day(2), CAP));

            assertThat(nextDay.status()).isEqualTo(WalletOperationStatus.REWARDED);
            assertThat(tallyOf(userId, day(1))).contains(CAP);
            assertThat(tallyOf(userId, day(2))).contains(2L);
        }

        @Test
        void anUncappedRewardNeverTouchesTheTallyEvenWhenTheCapIsFull() {
            setTally(userId, day(1), CAP);

            WalletReward explore = uncapped(3, "explore:ask:first", UUID.randomUUID());

            assertThat(explore.status()).isEqualTo(WalletOperationStatus.REWARDED);
            assertThat(tallyOf(userId, day(1))).contains(CAP);
            assertThat(scalar(Long.class, "SELECT count(*) FROM reward_tally WHERE user_id = ?", userId)).isEqualTo(1);
        }

        @Test
        void anAlreadyClaimedSourceDoesNotTouchTheTally() {
            RewardCap cap = RewardCap.of(day(1), CAP);
            rewardOnDay(1, 2, SOURCE, UUID.randomUUID(), cap);

            WalletReward second = rewardOnDay(1, 2, SOURCE, UUID.randomUUID(), cap);

            assertThat(second.status()).isEqualTo(WalletOperationStatus.ALREADY_CLAIMED);
            assertThat(tallyOf(userId, day(1))).contains(2L);
        }
    }

    @Nested
    class AcrossTheWalletCycle {

        @Test
        void settlesTheNewCycleBeforeItAddsTheRewardWhenTheUserWasActive() {
            recordActivity(userId, day(7));

            WalletReward reward = rewardOnDay(8, 2, SOURCE, UUID.randomUUID(), RewardCap.none());

            assertThat(reward.balanceAfter()).isEqualTo(GRANT + 2);
            assertThat(cycleNoOf(userId)).isEqualTo(2);
            assertThat(freeBalanceOf(userId)).isEqualTo(GRANT + 2);
            assertThat(ledgerOf(userId))
                    .containsExactly(
                            new LedgerRow("GRANT", GRANT, GRANT, 0, GRANT, 1),
                            new LedgerRow("EXPIRE", -GRANT, -GRANT, 0, 0, 1),
                            new LedgerRow("GRANT", GRANT, GRANT, 0, GRANT, 2),
                            new LedgerRow("REWARD", 2, 2, 0, GRANT + 2, 2));
        }

        @Test
        void expiresTheOldFreeTokensAndStartsTheNewCycleWithJustTheRewardWhenTheUserWasNotActive() {
            WalletReward reward = rewardOnDay(8, 3, SOURCE, UUID.randomUUID(), RewardCap.none());

            assertThat(reward.balanceAfter()).isEqualTo(3);
            assertThat(typesOf(ledgerOf(userId))).containsExactly("GRANT", "EXPIRE", "REWARD");
            assertThat(cycleOfLastReward(userId)).isEqualTo(2);
            assertThat(freeBalanceOf(userId)).isEqualTo(3);
        }

        @Test
        void keepsTheSameCycleOnTheLastDayOfTheCycle() {
            rewardOnDay(7, 2, SOURCE, UUID.randomUUID(), RewardCap.none());

            assertThat(typesOf(ledgerOf(userId))).containsExactly("GRANT", "REWARD");
            assertThat(cycleOfLastReward(userId)).isEqualTo(1);
        }

        @Test
        void neverExpiresThePaidBalanceWhenTheCycleRolls() {
            setBalances(userId, 20, 9);

            WalletReward reward = rewardOnDay(8, 2, SOURCE, UUID.randomUUID(), RewardCap.none());

            assertThat(reward.balanceAfter()).isEqualTo(11);
            assertThat(paidBalanceOf(userId)).isEqualTo(9);
            assertThat(freeBalanceOf(userId)).isEqualTo(2);
        }

        @Test
        void aRefusedRewardStillLeavesTheSettlementRowsForTheCallerToRollBack() {
            recordActivity(userId, day(7));

            WalletReward over = rewardOnDay(8, CAP + 1, SOURCE, UUID.randomUUID(), RewardCap.of(day(8), CAP));

            assertThat(over.status()).isEqualTo(WalletOperationStatus.CAP_REACHED);
            assertThat(typesOf(ledgerOf(userId))).containsExactly("GRANT", "EXPIRE", "GRANT");
            assertThat(cycleNoOf(userId)).isEqualTo(2);
            assertThat(freeBalanceOf(userId)).isEqualTo(GRANT);
        }
    }

    @Nested
    class TheLedgerStaysConsistent {

        @Test
        void sumsToTheBalanceAndNeverGoesNegativeAfterAMixOfOperations() {
            recordActivity(userId, day(7));
            RewardCap cap = RewardCap.of(day(8), CAP);
            rewardOnDay(1, 2, "daily:flip:2026-11-01", UUID.randomUUID(), RewardCap.of(day(1), CAP));
            UUID chargeKey = UUID.randomUUID();
            UUID readingId = createReadingOf(userId, day(1));
            wallets.charge(userId, 10, chargeKey, readingId, "2026-12-v1", rulesOn(day(1))).orElseThrow();
            wallets.refund(userId, readingId, chargeKey, rulesOn(day(1))).orElseThrow();
            rewardOnDay(8, 2, "daily:flip:2026-11-08", UUID.randomUUID(), cap);
            rewardOnDay(8, 3, "explore:ask:first", UUID.randomUUID(), RewardCap.none());
            rewardOnDay(8, 4, "daily:read:2026-11-08", UUID.randomUUID(), cap);

            assertThat(ledgerTotal(userId)).isEqualTo(balanceOf(userId));
            assertThat(lowestBalanceAfter(userId)).isGreaterThanOrEqualTo(0);
            assertThat(lastBalanceAfter(userId)).isEqualTo(balanceOf(userId));
        }
    }
}
