package vn.t3tarot.api.credit.wallet.repository;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import vn.t3tarot.api.common.idempotency.IdempotencyKey;
import vn.t3tarot.api.credit.CreditChargeOutcome;
import vn.t3tarot.api.credit.CreditChargeResult;
import vn.t3tarot.api.credit.CreditRewardOutcome;
import vn.t3tarot.api.credit.CreditRewardResult;
import vn.t3tarot.api.credit.CreditTestProperties;
import vn.t3tarot.api.credit.RaceRunner;
import vn.t3tarot.api.credit.RaceRunner.Attempt;
import vn.t3tarot.api.credit.RewardCap;
import vn.t3tarot.api.credit.RewardIntegrationTest;
import vn.t3tarot.api.credit.wallet.service.WalletFacade;

class CreditWalletHotPathRewardConcurrencyTest extends RewardIntegrationTest {

    private static final int PARALLEL = 20;
    private static final String SOURCE = "daily:flip:2026-11-01";

    @Autowired
    private WalletFacade credit;

    @Autowired
    private CreditWalletHotPathRepository wallets;

    private UUID userId;

    @BeforeEach
    void registerOnDayOneAndFreezeTheClock() {
        userId = createUserRegisteredAt(REGISTERED_ON_DAY_1);
        clock.freezeAt(noonOf(day(1)));
    }

    private void createWallet() {
        assertThat(wallets.createIfAbsent(userId, rulesOn(day(1)))).isTrue();
    }

    private static IdempotencyKey newKey() {
        return new IdempotencyKey(UUID.randomUUID());
    }

    private static long count(List<Attempt<CreditRewardResult>> attempts, CreditRewardOutcome outcome) {
        return attempts.stream()
                .filter(Attempt::succeeded)
                .filter(attempt -> attempt.value().outcome() == outcome)
                .count();
    }

    private static long countReplays(List<Attempt<CreditRewardResult>> attempts) {
        return attempts.stream()
                .filter(Attempt::succeeded)
                .filter(attempt -> attempt.value().replayed())
                .count();
    }

    private void assertLedgerMatchesTheBalance() {
        assertThat(ledgerTotal(userId)).isEqualTo(balanceOf(userId));
        assertThat(lowestBalanceAfter(userId)).isGreaterThanOrEqualTo(0);
        assertThat(lastBalanceAfter(userId)).isEqualTo(balanceOf(userId));
    }

    @Test
    void paysOnceWhenTwentyRequestsRaceWithTheSameKeyAndSourceAndTheWalletDoesNotExistYet() throws Exception {
        IdempotencyKey key = newKey();
        RewardCap cap = RewardCap.of(day(1), CAP);
        List<Callable<CreditRewardResult>> tasks = new ArrayList<>();
        for (int index = 0; index < PARALLEL; index++) {
            tasks.add(() -> credit.reward(userId, 2, SOURCE, key, cap));
        }

        List<Attempt<CreditRewardResult>> attempts = RaceRunner.race(tasks);

        assertThat(attempts).allMatch(Attempt::succeeded);
        assertThat(count(attempts, CreditRewardOutcome.REWARDED)).isEqualTo(PARALLEL);
        assertThat(countReplays(attempts)).isEqualTo(PARALLEL - 1);
        assertThat(countRewards(userId)).isEqualTo(1);
        assertThat(freeBalanceOf(userId)).isEqualTo(GRANT + 2);
        assertThat(tallyOf(userId, day(1))).contains(2L);
        assertThat(attempts).allSatisfy(attempt -> assertThat(attempt.value().rewardedAmount()).isEqualTo(2));
        assertThat(attempts).allSatisfy(attempt -> assertThat(attempt.value().balanceAfter()).isEqualTo(GRANT + 2));
        assertLedgerMatchesTheBalance();
    }

    @Test
    void paysExactlyOnceWhenTwentyRequestsRaceWithDifferentKeysForTheSameSource() throws Exception {
        createWallet();
        List<Callable<CreditRewardResult>> tasks = new ArrayList<>();
        for (int index = 0; index < PARALLEL; index++) {
            IdempotencyKey key = newKey();
            tasks.add(() -> credit.reward(userId, 2, SOURCE, key, RewardCap.of(day(1), CAP)));
        }

        List<Attempt<CreditRewardResult>> attempts = RaceRunner.race(tasks);

        assertThat(attempts).allMatch(Attempt::succeeded);
        assertThat(count(attempts, CreditRewardOutcome.REWARDED)).isEqualTo(1);
        assertThat(count(attempts, CreditRewardOutcome.ALREADY_CLAIMED)).isEqualTo(PARALLEL - 1);
        assertThat(countRewards(userId)).isEqualTo(1);
        assertThat(freeBalanceOf(userId)).isEqualTo(GRANT + 2);
        assertThat(tallyOf(userId, day(1))).contains(2L);
        assertLedgerMatchesTheBalance();
    }

    @Test
    void paysExactlyOnceWhenTwentyRequestsRaceWithTheSameKeyForDifferentSources() throws Exception {
        createWallet();
        IdempotencyKey key = newKey();
        List<Callable<CreditRewardResult>> tasks = new ArrayList<>();
        for (int index = 0; index < PARALLEL; index++) {
            String source = "daily:flip:" + index;
            tasks.add(() -> credit.reward(userId, 2, source, key, RewardCap.none()));
        }

        List<Attempt<CreditRewardResult>> attempts = RaceRunner.race(tasks);

        assertThat(attempts).allMatch(Attempt::succeeded);
        assertThat(count(attempts, CreditRewardOutcome.REWARDED)).isEqualTo(1);
        assertThat(count(attempts, CreditRewardOutcome.IDEMPOTENCY_KEY_REUSED)).isEqualTo(PARALLEL - 1);
        assertThat(countRewards(userId)).isEqualTo(1);
        assertThat(freeBalanceOf(userId)).isEqualTo(GRANT + 2);
        assertLedgerMatchesTheBalance();
    }

    @Test
    void neverPaysMoreThanTheCapWhenTwentyDifferentRewardsRaceForTheSameDay() throws Exception {
        createWallet();
        List<Callable<CreditRewardResult>> tasks = new ArrayList<>();
        for (int index = 0; index < PARALLEL; index++) {
            String source = "daily:mission:" + index;
            IdempotencyKey key = newKey();
            tasks.add(() -> credit.reward(userId, 2, source, key, RewardCap.of(day(1), CAP)));
        }

        List<Attempt<CreditRewardResult>> attempts = RaceRunner.race(tasks);

        assertThat(attempts).allMatch(Attempt::succeeded);
        assertThat(count(attempts, CreditRewardOutcome.REWARDED)).isEqualTo(CAP / 2);
        assertThat(count(attempts, CreditRewardOutcome.CAP_REACHED)).isEqualTo(PARALLEL - CAP / 2);
        assertThat(tallyOf(userId, day(1))).contains(CAP / 2 * 2);
        assertThat(countRewards(userId)).isEqualTo(CAP / 2);
        assertThat(freeBalanceOf(userId)).isEqualTo(GRANT + CAP / 2 * 2);
        assertLedgerMatchesTheBalance();
    }

    @Test
    void onlyOneOfTwoParallelRewardsThatBothWouldCrossTheCapSucceeds() throws Exception {
        createWallet();
        setTally(userId, day(1), CAP - 2);
        List<Callable<CreditRewardResult>> tasks = new ArrayList<>();
        for (int index = 0; index < 2; index++) {
            String source = "daily:mission:" + index;
            IdempotencyKey key = newKey();
            tasks.add(() -> credit.reward(userId, 2, source, key, RewardCap.of(day(1), CAP)));
        }

        List<Attempt<CreditRewardResult>> attempts = RaceRunner.race(tasks);

        assertThat(attempts).allMatch(Attempt::succeeded);
        assertThat(count(attempts, CreditRewardOutcome.REWARDED)).isEqualTo(1);
        assertThat(count(attempts, CreditRewardOutcome.CAP_REACHED)).isEqualTo(1);
        assertThat(tallyOf(userId, day(1))).contains(CAP - 2 + 2);
        assertThat(countRewards(userId)).isEqualTo(1);
        assertLedgerMatchesTheBalance();
    }

    @Test
    void rollsTheCycleOnceAndPaysEveryRewardWhenManyRewardsRaceAcrossTheBoundary() throws Exception {
        createWallet();
        recordActivity(userId, day(7));
        clock.freezeAt(noonOf(day(8)));
        List<Callable<CreditRewardResult>> tasks = new ArrayList<>();
        for (int index = 0; index < 10; index++) {
            String source = "explore:mission:" + index;
            IdempotencyKey key = newKey();
            tasks.add(() -> credit.reward(userId, 2, source, key, RewardCap.none()));
        }

        List<Attempt<CreditRewardResult>> attempts = RaceRunner.race(tasks);

        assertThat(attempts).allMatch(Attempt::succeeded);
        assertThat(count(attempts, CreditRewardOutcome.REWARDED)).isEqualTo(10);
        assertThat(countLedger(userId, "EXPIRE")).isEqualTo(1);
        assertThat(countLedger(userId, "GRANT")).isEqualTo(2);
        assertThat(cycleNoOf(userId)).isEqualTo(2);
        assertThat(freeBalanceOf(userId)).isEqualTo(GRANT + 20);
        assertThat(countRewards(userId)).isEqualTo(10);
        assertLedgerMatchesTheBalance();
    }

    @Test
    void keepsTheLedgerAndTheBalanceConsistentWhenChargesAndRewardsRaceTogether() throws Exception {
        createWallet();
        List<Callable<Object>> tasks = new ArrayList<>();
        for (int index = 0; index < 10; index++) {
            UUID readingId = createReadingOf(userId, day(1).minusDays(index + 1L));
            IdempotencyKey chargeKey = newKey();
            tasks.add(() -> credit.charge(userId, 10, chargeKey, readingId, CreditTestProperties.PRICE_VERSION));
            String source = "explore:mission:" + index;
            IdempotencyKey rewardKey = newKey();
            tasks.add(() -> credit.reward(userId, 2, source, rewardKey, RewardCap.none()));
        }

        List<Attempt<Object>> attempts = RaceRunner.race(tasks);

        assertThat(attempts).allMatch(Attempt::succeeded);
        long debits = countLedger(userId, "DEBIT");
        long rewards = countRewards(userId);
        assertThat(rewards).isEqualTo(10);
        assertThat(attempts.stream()
                        .filter(attempt -> attempt.value() instanceof CreditChargeResult result
                                && result.outcome() == CreditChargeOutcome.CHARGED)
                        .count())
                .isEqualTo(debits);
        assertThat(balanceOf(userId)).isEqualTo(GRANT + rewards * 2 - debits * 10);
        assertThat(balanceOf(userId)).isGreaterThanOrEqualTo(0);
        assertLedgerMatchesTheBalance();
    }

    @Test
    void theTallyUpsertAloneNeverExceedsTheCapWhenTwentyConnectionsRaceUnderReadCommitted() throws Exception {
        List<Callable<Boolean>> tasks = new ArrayList<>();
        for (int index = 0; index < PARALLEL; index++) {
            tasks.add(() -> jdbcClient.sql("""
                            INSERT INTO reward_tally (user_id, tally_date, earned_tokens)
                            SELECT :userId, :date, CAST(:amount AS bigint)
                            WHERE CAST(:amount AS bigint) <= CAST(:cap AS bigint)
                            ON CONFLICT (user_id, tally_date) DO UPDATE
                                SET earned_tokens = reward_tally.earned_tokens + CAST(:amount AS bigint)
                                WHERE reward_tally.earned_tokens + CAST(:amount AS bigint) <= CAST(:cap AS bigint)
                            RETURNING earned_tokens
                            """)
                    .param("userId", userId)
                    .param("date", day(1))
                    .param("amount", 2L)
                    .param("cap", CAP)
                    .query(Long.class)
                    .optional()
                    .isPresent());
        }

        List<Attempt<Boolean>> attempts = RaceRunner.race(tasks);

        assertThat(attempts).allMatch(Attempt::succeeded);
        assertThat(attempts.stream().filter(attempt -> attempt.value()).count()).isEqualTo(CAP / 2);
        assertThat(tallyOf(userId, day(1))).contains(CAP / 2 * 2);
    }
}
