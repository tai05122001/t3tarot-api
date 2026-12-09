package vn.t3tarot.api.credit.wallet.repository;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import vn.t3tarot.api.common.constant.CommonErrorCode;
import vn.t3tarot.api.common.error.ApiException;
import vn.t3tarot.api.common.idempotency.IdempotencyKey;
import vn.t3tarot.api.credit.CreditChargeOutcome;
import vn.t3tarot.api.credit.CreditChargeResult;
import vn.t3tarot.api.credit.CreditIntegrationTest;
import vn.t3tarot.api.credit.CreditRefundOutcome;
import vn.t3tarot.api.credit.CreditRefundResult;
import vn.t3tarot.api.credit.CreditTestProperties;
import vn.t3tarot.api.credit.RaceRunner;
import vn.t3tarot.api.credit.RaceRunner.Attempt;
import vn.t3tarot.api.credit.wallet.service.WalletFacade;

class CreditWalletHotPathRepositoryConcurrencyTest extends CreditIntegrationTest {

    private static final int PARALLEL = 20;
    private static final long COST = 10;
    private static final LocalDate FIRST_READING_DAY = LocalDate.of(2026, 10, 1);

    @Autowired
    private WalletFacade credit;

    @Autowired
    private CreditWalletHotPathRepository wallets;

    private long ledgerSum(UUID userId) {
        return scalar(Long.class, "SELECT COALESCE(sum(amount), 0) FROM credit_ledger WHERE user_id = ?", userId);
    }

    private long countOutcome(List<Attempt<CreditChargeResult>> attempts, CreditChargeOutcome outcome) {
        return attempts.stream()
                .filter(Attempt::succeeded)
                .filter(attempt -> attempt.value().outcome() == outcome)
                .count();
    }

    @Test
    void neverOverspendsWhenTwentyChargesRaceForAWalletThatPaysFive() throws Exception {
        UUID userId = createUser();
        List<Callable<CreditChargeResult>> tasks = new ArrayList<>();
        for (int index = 0; index < PARALLEL; index++) {
            UUID readingId = createReadingOf(userId, FIRST_READING_DAY.plusDays(index));
            IdempotencyKey key = new IdempotencyKey(UUID.randomUUID());
            tasks.add(() -> credit.charge(userId, COST, key, readingId, CreditTestProperties.PRICE_VERSION));
        }

        List<Attempt<CreditChargeResult>> attempts = RaceRunner.race(tasks);

        assertThat(attempts).allMatch(Attempt::succeeded);
        assertThat(countOutcome(attempts, CreditChargeOutcome.CHARGED)).isEqualTo(GRANT / COST);
        assertThat(countOutcome(attempts, CreditChargeOutcome.INSUFFICIENT_BALANCE))
                .isEqualTo(PARALLEL - GRANT / COST);
        assertThat(freeBalanceOf(userId)).isZero();
        assertThat(paidBalanceOf(userId)).isZero();
        assertThat(countLedger(userId, "DEBIT")).isEqualTo(GRANT / COST);
        assertThat(countLedger(userId, "GRANT")).isEqualTo(1);
        assertThat(ledgerSum(userId)).isEqualTo(freeBalanceOf(userId) + paidBalanceOf(userId));
    }

    @Test
    void chargesOnlyOnceWhenTheSameIdempotencyKeyRacesFromManyThreads() throws Exception {
        UUID userId = createUser();
        UUID readingId = createReadingOf(userId, FIRST_READING_DAY);
        IdempotencyKey key = new IdempotencyKey(UUID.randomUUID());
        List<Callable<CreditChargeResult>> tasks = new ArrayList<>();
        for (int index = 0; index < 10; index++) {
            tasks.add(() -> credit.charge(userId, COST, key, readingId, CreditTestProperties.PRICE_VERSION));
        }

        List<Attempt<CreditChargeResult>> attempts = RaceRunner.race(tasks);

        assertThat(countOutcome(attempts, CreditChargeOutcome.CHARGED)).isEqualTo(1);
        assertThat(attempts.stream().filter(attempt -> !attempt.succeeded()))
                .allSatisfy(attempt -> assertThat(attempt.error())
                        .isInstanceOfSatisfying(ApiException.class, ex -> assertThat(ex.getErrorCode())
                                .isEqualTo(CommonErrorCode.IDEMPOTENCY_KEY_IN_PROGRESS)));
        assertThat(countOutcome(attempts, CreditChargeOutcome.INSUFFICIENT_BALANCE)).isZero();
        assertThat(countLedger(userId, "DEBIT")).isEqualTo(1);
        assertThat(freeBalanceOf(userId)).isEqualTo(GRANT - COST);
    }

    @Test
    void refundsExactlyOnceWhenManyRefundsRaceForTheSameCharge() throws Exception {
        UUID userId = createUser();
        UUID readingId = createReadingOf(userId, FIRST_READING_DAY);
        IdempotencyKey key = new IdempotencyKey(UUID.randomUUID());
        credit.charge(userId, COST, key, readingId, CreditTestProperties.PRICE_VERSION).requireCharged();
        List<Callable<CreditRefundResult>> tasks = new ArrayList<>();
        for (int index = 0; index < 8; index++) {
            tasks.add(() -> credit.refund(userId, readingId, key));
        }

        List<Attempt<CreditRefundResult>> attempts = RaceRunner.race(tasks);

        assertThat(attempts).allMatch(Attempt::succeeded);
        assertThat(attempts.stream()
                        .filter(attempt -> attempt.value().outcome() == CreditRefundOutcome.REFUNDED)
                        .count())
                .isEqualTo(1);
        assertThat(attempts.stream()
                        .filter(attempt -> attempt.value().outcome() == CreditRefundOutcome.ALREADY_REFUNDED)
                        .count())
                .isEqualTo(7);
        assertThat(countLedger(userId, "REFUND")).isEqualTo(1);
        assertThat(freeBalanceOf(userId)).isEqualTo(GRANT);
        assertThat(ledgerSum(userId)).isEqualTo(GRANT);
    }

    @Test
    void rollsTheCycleOnceWhenManyViewsRaceAcrossTheBoundary() throws Exception {
        UUID userId = createUserRegisteredAt(REGISTERED_ON_DAY_1);
        assertThat(wallets.createIfAbsent(userId, rulesOn(day(1)))).isTrue();
        recordActivity(userId, day(7));
        clock.freezeAt(noonOf(day(8)));
        List<Callable<Integer>> tasks = new ArrayList<>();
        for (int index = 0; index < 10; index++) {
            tasks.add(() -> credit.view(userId).cycleNo());
        }

        List<Attempt<Integer>> attempts = RaceRunner.race(tasks);

        assertThat(attempts).allMatch(Attempt::succeeded);
        assertThat(attempts).allSatisfy(attempt -> assertThat(attempt.value()).isEqualTo(2));
        assertThat(countLedger(userId, "EXPIRE")).isEqualTo(1);
        assertThat(countLedger(userId, "GRANT")).isEqualTo(2);
        assertThat(freeBalanceOf(userId)).isEqualTo(GRANT);
        assertThat(ledgerSum(userId)).isEqualTo(GRANT);
    }

    @Test
    void neverGoesNegativeWhenChargesRaceAgainstAMixedFreeAndPaidBalance() throws Exception {
        UUID userId = createUserRegisteredAt(REGISTERED_ON_DAY_1);
        assertThat(wallets.createIfAbsent(userId, rulesOn(day(1)))).isTrue();
        clock.freezeAt(noonOf(day(1)));
        setBalances(userId, 12, 13);
        List<Callable<CreditChargeResult>> tasks = new ArrayList<>();
        for (int index = 0; index < PARALLEL; index++) {
            UUID readingId = createReadingOf(userId, FIRST_READING_DAY.plusDays(index));
            IdempotencyKey key = new IdempotencyKey(UUID.randomUUID());
            tasks.add(() -> credit.charge(userId, COST, key, readingId, CreditTestProperties.PRICE_VERSION));
        }

        List<Attempt<CreditChargeResult>> attempts = RaceRunner.race(tasks);

        assertThat(attempts).allMatch(Attempt::succeeded);
        assertThat(countOutcome(attempts, CreditChargeOutcome.CHARGED)).isEqualTo(2);
        assertThat(freeBalanceOf(userId)).isGreaterThanOrEqualTo(0);
        assertThat(paidBalanceOf(userId)).isGreaterThanOrEqualTo(0);
        assertThat(freeBalanceOf(userId) + paidBalanceOf(userId)).isEqualTo(5);
    }
}
