package vn.t3tarot.api.credit.wallet.repository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataAccessException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.DuplicateKeyException;
import vn.t3tarot.api.credit.CreditIntegrationTest;
import vn.t3tarot.api.credit.CreditTestProperties;
import vn.t3tarot.api.credit.wallet.entity.WalletOperation;
import vn.t3tarot.api.credit.wallet.enumeration.WalletOperationStatus;

class CreditWalletHotPathRepositoryTest extends CreditIntegrationTest {

    private static final String VERSION = CreditTestProperties.PRICE_VERSION;

    @Autowired
    private CreditWalletHotPathRepository wallets;

    private UUID userId;

    @BeforeEach
    void registerOnDayOne() {
        userId = createUserRegisteredAt(REGISTERED_ON_DAY_1);
    }

    private void createWalletOnDayOne() {
        assertThat(wallets.createIfAbsent(userId, rulesOn(day(1)))).isTrue();
    }

    private WalletOperation settleOn(int dayNumber) {
        return wallets.settle(userId, rulesOn(day(dayNumber))).orElseThrow();
    }

    private WalletOperation charge(int dayNumber, long cost, UUID key, UUID readingId) {
        return wallets.charge(userId, cost, key, readingId, VERSION, rulesOn(day(dayNumber))).orElseThrow();
    }

    private static List<String> typesOf(List<LedgerRow> rows) {
        return rows.stream().map(LedgerRow::type).toList();
    }

    @Nested
    class CreatingTheWallet {

        @Test
        void grantsTheFirstCycleOnceAndWritesOneGrantRow() {
            createWalletOnDayOne();

            assertThat(wallets.createIfAbsent(userId, rulesOn(day(1)))).isFalse();

            assertThat(freeBalanceOf(userId)).isEqualTo(GRANT);
            assertThat(paidBalanceOf(userId)).isZero();
            assertThat(cycleNoOf(userId)).isEqualTo(1);
            assertThat(scalar(LocalDate.class, "SELECT cycle_start FROM credit_wallet WHERE user_id = ?", userId))
                    .isEqualTo(day(1));
            assertThat(ledgerOf(userId)).containsExactly(new LedgerRow("GRANT", GRANT, GRANT, 0, GRANT, 1));
        }

        @Test
        void doesNotCreateAWalletForAnAccountThatIsNotActive() {
            UUID lockedUser = createUser("BLOCKED", 7, "LOCKED");

            assertThat(wallets.createIfAbsent(lockedUser, rulesOn(day(1)))).isFalse();

            assertThat(scalar(Long.class, "SELECT count(*) FROM credit_wallet WHERE user_id = ?", lockedUser)).isZero();
        }

        @Test
        void anchorsTheCycleOnTheVietnamRegistrationDate() {
            UUID justAfterMidnight = createUserRegisteredAt(Instant.parse("2026-11-01T17:00:00Z"));
            UUID justBeforeMidnight = createUserRegisteredAt(Instant.parse("2026-11-01T16:59:59.999Z"));

            wallets.createIfAbsent(justAfterMidnight, rulesOn(day(1)));
            wallets.createIfAbsent(justBeforeMidnight, rulesOn(day(1)));

            assertThat(scalar(LocalDate.class, "SELECT cycle_start FROM credit_wallet WHERE user_id = ?", justAfterMidnight))
                    .isEqualTo(day(2));
            assertThat(scalar(LocalDate.class, "SELECT cycle_start FROM credit_wallet WHERE user_id = ?", justBeforeMidnight))
                    .isEqualTo(day(1));
        }

        @Test
        void settleAnswersNothingWhenTheWalletDoesNotExist() {
            assertThat(wallets.settle(userId, rulesOn(day(1)))).isEmpty();
        }
    }

    @Nested
    class SettlingTheCycle {

        @BeforeEach
        void createWallet() {
            createWalletOnDayOne();
        }

        @Test
        void keepsTheSameCycleThroughTheSeventhDay() {
            WalletOperation settled = settleOn(7);

            assertThat(settled.status()).isEqualTo(WalletOperationStatus.SETTLED);
            assertThat(settled.cycleNo()).isEqualTo(1);
            assertThat(settled.cycleStart()).isEqualTo(day(1));
            assertThat(settled.freeBalance()).isEqualTo(GRANT);
            assertThat(typesOf(ledgerOf(userId))).containsExactly("GRANT");
        }

        @Test
        void grantsTheNextCycleWhenTheUserWasActiveTheDayBeforeTheBoundary() {
            recordActivity(userId, day(7));

            WalletOperation settled = settleOn(8);

            assertThat(settled.cycleNo()).isEqualTo(2);
            assertThat(settled.cycleStart()).isEqualTo(day(8));
            assertThat(settled.freeBalance()).isEqualTo(GRANT);
            assertThat(ledgerOf(userId))
                    .containsExactly(
                            new LedgerRow("GRANT", GRANT, GRANT, 0, GRANT, 1),
                            new LedgerRow("EXPIRE", -GRANT, -GRANT, 0, 0, 1),
                            new LedgerRow("GRANT", GRANT, GRANT, 0, GRANT, 2));
        }

        @Test
        void grantsWhenTheLastActivityIsExactlySevenDaysBeforeTheBoundary() {
            recordActivity(userId, day(1));

            assertThat(settleOn(8).freeBalance()).isEqualTo(GRANT);
        }

        @Test
        void doesNotGrantWhenTheLastActivityIsEightDaysBeforeTheBoundary() {
            recordActivity(userId, day(7));
            settleOn(8);

            WalletOperation settled = settleOn(15);

            assertThat(settled.cycleNo()).isEqualTo(3);
            assertThat(settled.freeBalance()).isZero();
            assertThat(countLedger(userId, "GRANT")).isEqualTo(2);
            assertThat(countLedger(userId, "EXPIRE")).isEqualTo(2);
        }

        @Test
        void resumesGrantingOnTheNextBoundaryAfterTheUserReturns() {
            recordActivity(userId, day(7));
            settleOn(8);
            settleOn(15);
            recordActivity(userId, day(16));

            WalletOperation settled = settleOn(22);

            assertThat(settled.cycleNo()).isEqualTo(4);
            assertThat(settled.freeBalance()).isEqualTo(GRANT);
        }

        @Test
        void doesNotGrantWhenNoActivityWasEverRecorded() {
            WalletOperation settled = settleOn(8);

            assertThat(settled.cycleNo()).isEqualTo(2);
            assertThat(settled.freeBalance()).isZero();
            assertThat(typesOf(ledgerOf(userId))).containsExactly("GRANT", "EXPIRE");
        }

        @Test
        void doesNotCountActivityOnTheBoundaryDayItself() {
            recordActivity(userId, day(8));

            assertThat(settleOn(8).freeBalance()).isZero();
        }

        @Test
        void doesNotMakeUpForMissedCyclesWhenTheUserComesBackLate() {
            WalletOperation settled = settleOn(40);

            assertThat(settled.cycleNo()).isEqualTo(6);
            assertThat(settled.cycleStart()).isEqualTo(day(36));
            assertThat(settled.freeBalance()).isZero();
            assertThat(typesOf(ledgerOf(userId))).containsExactly("GRANT", "EXPIRE");
        }

        @Test
        void judgesTheLatestBoundaryOnlyWhenSeveralCyclesPassedUntouched() {
            recordActivity(userId, day(33));

            WalletOperation settled = settleOn(40);

            assertThat(settled.cycleNo()).isEqualTo(6);
            assertThat(settled.freeBalance()).isEqualTo(GRANT);
            assertThat(ledgerOf(userId))
                    .containsExactly(
                            new LedgerRow("GRANT", GRANT, GRANT, 0, GRANT, 1),
                            new LedgerRow("EXPIRE", -GRANT, -GRANT, 0, 0, 1),
                            new LedgerRow("GRANT", GRANT, GRANT, 0, GRANT, 6));
        }

        @Test
        void expiresUnusedFreeTokensButKeepsPaidTokens() {
            setBalances(userId, 30, 20);
            recordActivity(userId, day(7));

            WalletOperation settled = settleOn(8);

            assertThat(settled.freeBalance()).isEqualTo(GRANT);
            assertThat(settled.paidBalance()).isEqualTo(20);
            assertThat(ledgerOf(userId))
                    .contains(
                            new LedgerRow("EXPIRE", -30, -30, 0, 20, 1),
                            new LedgerRow("GRANT", GRANT, GRANT, 0, 70, 2));
        }

        @Test
        void writesNothingMoreWhenSettledTwiceInTheSameCycle() {
            recordActivity(userId, day(7));
            settleOn(8);
            long rowsAfterFirst = scalar(Long.class, "SELECT count(*) FROM credit_ledger WHERE user_id = ?", userId);

            WalletOperation again = settleOn(10);

            assertThat(again.cycleNo()).isEqualTo(2);
            assertThat(scalar(Long.class, "SELECT count(*) FROM credit_ledger WHERE user_id = ?", userId))
                    .isEqualTo(rowsAfterFirst);
        }

        @Test
        void neverMovesTheCycleBackwardsWhenTheGivenDateIsEarlier() {
            recordActivity(userId, day(7));
            settleOn(8);

            WalletOperation settled = settleOn(3);

            assertThat(settled.cycleNo()).isEqualTo(2);
            assertThat(settled.cycleStart()).isEqualTo(day(8));
            assertThat(settled.freeBalance()).isEqualTo(GRANT);
        }

        @Test
        void answersNothingWhenTheAccountIsNoLongerActive() {
            jdbcClient.sql("UPDATE app_user SET status = 'LOCKED' WHERE id = :id").param("id", userId).update();

            assertThat(wallets.settle(userId, rulesOn(day(8)))).isEmpty();
            assertThat(cycleNoOf(userId)).isEqualTo(1);
        }
    }

    @Nested
    class Charging {

        private UUID readingId;

        @BeforeEach
        void createWalletAndReading() {
            createWalletOnDayOne();
            readingId = createReadingOf(userId, day(1));
        }

        @Test
        void takesFreeTokensFirstAndRecordsTheDebit() {
            UUID key = UUID.randomUUID();

            WalletOperation charged = charge(1, 10, key, readingId);

            assertThat(charged.status()).isEqualTo(WalletOperationStatus.CHARGED);
            assertThat(charged.freeBalance()).isEqualTo(40);
            assertThat(charged.paidBalance()).isZero();
            assertThat(ledgerOf(userId))
                    .contains(new LedgerRow("DEBIT", -10, -10, 0, 40, 1));
            assertThat(scalar(
                            UUID.class,
                            "SELECT reading_id FROM credit_ledger WHERE user_id = ? AND entry_type = 'DEBIT'",
                            userId))
                    .isEqualTo(readingId);
            assertThat(scalar(
                            String.class,
                            "SELECT price_version FROM credit_ledger WHERE user_id = ? AND entry_type = 'DEBIT'",
                            userId))
                    .isEqualTo(VERSION);
        }

        @Test
        void spillsOverToPaidTokensWhenFreeTokensRunOut() {
            setBalances(userId, 5, 20);

            WalletOperation charged = charge(1, 15, UUID.randomUUID(), readingId);

            assertThat(charged.freeBalance()).isZero();
            assertThat(charged.paidBalance()).isEqualTo(10);
            assertThat(ledgerOf(userId)).contains(new LedgerRow("DEBIT", -15, -5, -10, 10, 1));
        }

        @Test
        void allowsSpendingTheExactBalance() {
            setBalances(userId, 5, 5);

            WalletOperation charged = charge(1, 10, UUID.randomUUID(), readingId);

            assertThat(charged.status()).isEqualTo(WalletOperationStatus.CHARGED);
            assertThat(charged.totalBalance()).isZero();
        }

        @Test
        void refusesWhenTheBalanceIsOneTokenShort() {
            setBalances(userId, 5, 4);

            WalletOperation result = charge(1, 10, UUID.randomUUID(), readingId);

            assertThat(result.status()).isEqualTo(WalletOperationStatus.INSUFFICIENT_BALANCE);
            assertThat(freeBalanceOf(userId)).isEqualTo(5);
            assertThat(paidBalanceOf(userId)).isEqualTo(4);
            assertThat(countLedger(userId, "DEBIT")).isZero();
        }

        @Test
        void doesNotDebitTwiceWhenTheSameKeyIsSentAgain() {
            UUID key = UUID.randomUUID();
            charge(1, 10, key, readingId);

            WalletOperation replay = charge(1, 10, key, readingId);

            assertThat(replay.status()).isEqualTo(WalletOperationStatus.ALREADY_CHARGED);
            assertThat(replay.freeBalance()).isEqualTo(40);
            assertThat(freeBalanceOf(userId)).isEqualTo(40);
            assertThat(countLedger(userId, "DEBIT")).isEqualTo(1);
        }

        @Test
        void treatsTheSameKeyOfAnotherUserAsADifferentCharge() {
            UUID key = UUID.randomUUID();
            charge(1, 10, key, readingId);
            UUID otherUser = createUserRegisteredAt(REGISTERED_ON_DAY_1);
            wallets.createIfAbsent(otherUser, rulesOn(day(1)));
            UUID otherReading = createReadingOf(otherUser, day(1));

            WalletOperation other = wallets.charge(otherUser, 10, key, otherReading, VERSION, rulesOn(day(1)))
                    .orElseThrow();

            assertThat(other.status()).isEqualTo(WalletOperationStatus.CHARGED);
            assertThat(freeBalanceOf(otherUser)).isEqualTo(40);
            assertThat(freeBalanceOf(userId)).isEqualTo(40);
        }

        @Test
        void settlesTheCycleBeforeDebitingInTheSameStatement() {
            recordActivity(userId, day(7));

            WalletOperation charged = charge(8, 10, UUID.randomUUID(), readingId);

            assertThat(charged.status()).isEqualTo(WalletOperationStatus.CHARGED);
            assertThat(charged.cycleNo()).isEqualTo(2);
            assertThat(charged.freeBalance()).isEqualTo(40);
            assertThat(ledgerOf(userId))
                    .containsExactly(
                            new LedgerRow("GRANT", GRANT, GRANT, 0, GRANT, 1),
                            new LedgerRow("EXPIRE", -GRANT, -GRANT, 0, 0, 1),
                            new LedgerRow("GRANT", GRANT, GRANT, 0, GRANT, 2),
                            new LedgerRow("DEBIT", -10, -10, 0, 40, 2));
        }

        @Test
        void keepsTheCycleRollEvenWhenTheChargeIsRefusedAfterExpiry() {
            WalletOperation result = charge(8, 10, UUID.randomUUID(), readingId);

            assertThat(result.status()).isEqualTo(WalletOperationStatus.INSUFFICIENT_BALANCE);
            assertThat(cycleNoOf(userId)).isEqualTo(2);
            assertThat(freeBalanceOf(userId)).isZero();
            assertThat(countLedger(userId, "EXPIRE")).isEqualTo(1);
            assertThat(countLedger(userId, "DEBIT")).isZero();
        }

        @Test
        void answersNothingWhenTheAccountIsNoLongerActive() {
            jdbcClient.sql("UPDATE app_user SET status = 'LOCKED' WHERE id = :id").param("id", userId).update();

            Optional<WalletOperation> result =
                    wallets.charge(userId, 10, UUID.randomUUID(), readingId, VERSION, rulesOn(day(1)));

            assertThat(result).isEmpty();
            assertThat(freeBalanceOf(userId)).isEqualTo(GRANT);
        }

        @Test
        void answersNothingForAUserWithoutAWallet() {
            UUID stranger = createUser();

            assertThat(wallets.charge(stranger, 10, UUID.randomUUID(), readingId, VERSION, rulesOn(day(1))))
                    .isEmpty();
        }
    }

    @Nested
    class Refunding {

        private UUID readingId;
        private UUID key;

        @BeforeEach
        void chargeFifteenAcrossBothBuckets() {
            createWalletOnDayOne();
            readingId = createReadingOf(userId, day(1));
            key = UUID.randomUUID();
            setBalances(userId, 5, 20);
            charge(1, 15, key, readingId);
        }

        private WalletOperation refund(int dayNumber, UUID chargeKey, UUID forReading) {
            return wallets.refund(userId, forReading, chargeKey, rulesOn(day(dayNumber))).orElseThrow();
        }

        @Test
        void givesBackTheSameBucketsExactlyOnce() {
            WalletOperation refunded = refund(1, key, readingId);

            assertThat(refunded.status()).isEqualTo(WalletOperationStatus.REFUNDED);
            assertThat(refunded.freeBalance()).isEqualTo(5);
            assertThat(refunded.paidBalance()).isEqualTo(20);
            assertThat(ledgerOf(userId)).contains(new LedgerRow("REFUND", 15, 5, 10, 25, 1));

            WalletOperation again = refund(1, key, readingId);

            assertThat(again.status()).isEqualTo(WalletOperationStatus.ALREADY_REFUNDED);
            assertThat(again.freeBalance()).isEqualTo(5);
            assertThat(again.paidBalance()).isEqualTo(20);
            assertThat(countLedger(userId, "REFUND")).isEqualTo(1);
        }

        @Test
        void refusesAnUnknownChargeKey() {
            assertThat(refund(1, UUID.randomUUID(), readingId).status()).isEqualTo(WalletOperationStatus.NOT_CHARGED);
            assertThat(countLedger(userId, "REFUND")).isZero();
        }

        @Test
        void refusesAChargeKeyThatBelongsToAnotherReading() {
            UUID otherReading = createReadingOf(userId, day(2));

            assertThat(refund(1, key, otherReading).status()).isEqualTo(WalletOperationStatus.NOT_CHARGED);
            assertThat(freeBalanceOf(userId)).isZero();
        }

        @Test
        void refusesAnotherUsersChargeKey() {
            UUID attacker = createUserRegisteredAt(REGISTERED_ON_DAY_1);
            wallets.createIfAbsent(attacker, rulesOn(day(1)));

            WalletOperation result =
                    wallets.refund(attacker, readingId, key, rulesOn(day(1))).orElseThrow();

            assertThat(result.status()).isEqualTo(WalletOperationStatus.NOT_CHARGED);
            assertThat(freeBalanceOf(attacker)).isEqualTo(GRANT);
            assertThat(freeBalanceOf(userId)).isZero();
        }

        @Test
        void refusesWhenTheChargeWasRefusedForLackOfBalance() {
            UUID refusedKey = UUID.randomUUID();
            assertThat(charge(1, 500, refusedKey, readingId).status())
                    .isEqualTo(WalletOperationStatus.INSUFFICIENT_BALANCE);

            assertThat(refund(1, refusedKey, readingId).status()).isEqualTo(WalletOperationStatus.NOT_CHARGED);
        }

        @Test
        void creditsTheFreePortionToTheCurrentCycleWhenTheCycleChangedMeanwhile() {
            recordActivity(userId, day(7));

            WalletOperation refunded = refund(8, key, readingId);

            assertThat(refunded.status()).isEqualTo(WalletOperationStatus.REFUNDED);
            assertThat(refunded.cycleNo()).isEqualTo(2);
            assertThat(refunded.freeBalance()).isEqualTo(GRANT + 5);
            assertThat(refunded.paidBalance()).isEqualTo(20);
            assertThat(scalar(
                            Integer.class,
                            "SELECT cycle_no FROM credit_ledger WHERE user_id = ? AND entry_type = 'REFUND'",
                            userId))
                    .isEqualTo(2);
        }
    }

    @Nested
    class GuardingTheLedger {

        @BeforeEach
        void createWallet() {
            createWalletOnDayOne();
        }

        @Test
        void rejectsUpdatingAnEntry() {
            assertThatThrownBy(() -> jdbcClient
                            .sql("UPDATE credit_ledger SET amount = amount WHERE user_id = :userId")
                            .param("userId", userId)
                            .update())
                    .isInstanceOf(DataAccessException.class)
                    .hasMessageContaining("credit_ledger is append-only");
        }

        @Test
        void rejectsDeletingAnEntry() {
            assertThatThrownBy(() -> jdbcClient
                            .sql("DELETE FROM credit_ledger WHERE user_id = :userId")
                            .param("userId", userId)
                            .update())
                    .isInstanceOf(DataAccessException.class)
                    .hasMessageContaining("credit_ledger is append-only");
        }

        @Test
        void rejectsANegativeBalance() {
            assertThatThrownBy(() -> setBalances(userId, -1, 0)).isInstanceOf(DataIntegrityViolationException.class);
            assertThatThrownBy(() -> setBalances(userId, 0, -1)).isInstanceOf(DataIntegrityViolationException.class);
        }

        @Test
        void rejectsASecondGrantForTheSameCycle() {
            assertThatThrownBy(() -> jdbcClient
                            .sql("""
                                    INSERT INTO credit_ledger (user_id, entry_type, amount, free_delta, paid_delta,
                                                               balance_after, cycle_no)
                                    VALUES (:userId, 'GRANT', 50, 50, 0, 100, 1)
                                    """)
                            .param("userId", userId)
                            .update())
                    .isInstanceOf(DuplicateKeyException.class);
        }

        @Test
        void rejectsAnEntryWhoseAmountDoesNotMatchItsParts() {
            assertThatThrownBy(() -> jdbcClient
                            .sql("""
                                    INSERT INTO credit_ledger (user_id, entry_type, amount, free_delta, paid_delta,
                                                               balance_after, cycle_no)
                                    VALUES (:userId, 'TOPUP', 10, 5, 0, 60, 1)
                                    """)
                            .param("userId", userId)
                            .update())
                    .isInstanceOf(DataIntegrityViolationException.class);
        }
    }
}
