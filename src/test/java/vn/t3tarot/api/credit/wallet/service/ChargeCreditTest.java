package vn.t3tarot.api.credit.wallet.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static vn.t3tarot.api.credit.wallet.service.WalletServiceTestSupport.KEY;
import static vn.t3tarot.api.credit.wallet.service.WalletServiceTestSupport.LAST_MILLI_OF_DAY;
import static vn.t3tarot.api.credit.wallet.service.WalletServiceTestSupport.READING_OF_USER_A;
import static vn.t3tarot.api.credit.wallet.service.WalletServiceTestSupport.USER_A;
import static vn.t3tarot.api.credit.wallet.service.WalletServiceTestSupport.operation;
import static vn.t3tarot.api.credit.wallet.service.WalletServiceTestSupport.rulesFactoryAt;

import java.util.Optional;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DuplicateKeyException;
import vn.t3tarot.api.common.constant.CommonErrorCode;
import vn.t3tarot.api.common.error.ApiException;
import vn.t3tarot.api.credit.CreditChargeOutcome;
import vn.t3tarot.api.credit.CreditChargeResult;
import vn.t3tarot.api.credit.CreditTestProperties;
import vn.t3tarot.api.credit.wallet.entity.SettlementRules;
import vn.t3tarot.api.credit.wallet.entity.WalletOperation;
import vn.t3tarot.api.credit.wallet.enumeration.WalletOperationStatus;
import vn.t3tarot.api.credit.wallet.repository.CreditWalletHotPathRepository;

class ChargeCreditTest {

    private static final String VERSION = CreditTestProperties.PRICE_VERSION;

    private final CreditWalletHotPathRepository wallets = mock(CreditWalletHotPathRepository.class);
    private final ChargeCredit chargeCredit =
            new ChargeCredit(rulesFactoryAt(LAST_MILLI_OF_DAY), new WalletCreation(wallets), wallets);

    private Optional<WalletOperation> chargeOf10() {
        return wallets.charge(
                eq(USER_A), eq(10L), eq(KEY.value()), eq(READING_OF_USER_A), eq(VERSION), any(SettlementRules.class));
    }

    private void stubCharge(Optional<WalletOperation> result) {
        when(chargeOf10()).thenReturn(result);
    }

    @Nested
    class MappingTheWalletAnswer {

        @Test
        void reportsChargedWithTheBalancesAfterTheDebit() {
            stubCharge(Optional.of(operation(WalletOperationStatus.CHARGED, 40, 0)));

            CreditChargeResult result = chargeCredit.execute(USER_A, 10, KEY, READING_OF_USER_A, VERSION);

            assertThat(result.outcome()).isEqualTo(CreditChargeOutcome.CHARGED);
            assertThat(result.freeBalance()).isEqualTo(40);
            assertThat(result.paidBalance()).isZero();
            assertThat(result.totalBalance()).isEqualTo(40);
            assertThat(result.isCharged()).isTrue();
        }

        @Test
        void reportsAReplayAsAlreadyCharged() {
            stubCharge(Optional.of(operation(WalletOperationStatus.ALREADY_CHARGED, 40, 0)));

            CreditChargeResult result = chargeCredit.execute(USER_A, 10, KEY, READING_OF_USER_A, VERSION);

            assertThat(result.outcome()).isEqualTo(CreditChargeOutcome.ALREADY_CHARGED);
            assertThat(result.isCharged()).isTrue();
        }

        @Test
        void reportsInsufficientBalanceWithoutThrowing() {
            stubCharge(Optional.of(operation(WalletOperationStatus.INSUFFICIENT_BALANCE, 5, 0)));

            CreditChargeResult result = chargeCredit.execute(USER_A, 10, KEY, READING_OF_USER_A, VERSION);

            assertThat(result.outcome()).isEqualTo(CreditChargeOutcome.INSUFFICIENT_BALANCE);
            assertThat(result.isCharged()).isFalse();
        }

        @Test
        void refusesAStatusThatIsNotAChargeStatus() {
            stubCharge(Optional.of(operation(WalletOperationStatus.REFUNDED, 40, 0)));

            assertThatThrownBy(() -> chargeCredit.execute(USER_A, 10, KEY, READING_OF_USER_A, VERSION))
                    .isInstanceOf(IllegalStateException.class);
        }
    }

    @Nested
    class WhenTheWalletDoesNotExistYet {

        @Test
        void createsItAndChargesAgain() {
            when(chargeOf10())
                    .thenReturn(Optional.empty())
                    .thenReturn(Optional.of(operation(WalletOperationStatus.CHARGED, 40, 0)));

            CreditChargeResult result = chargeCredit.execute(USER_A, 10, KEY, READING_OF_USER_A, VERSION);

            assertThat(result.outcome()).isEqualTo(CreditChargeOutcome.CHARGED);
            verify(wallets).createIfAbsent(eq(USER_A), any(SettlementRules.class));
        }

        @Test
        void answersForbiddenWhenTheAccountCannotOwnAWallet() {
            stubCharge(Optional.empty());

            assertThatThrownBy(() -> chargeCredit.execute(USER_A, 10, KEY, READING_OF_USER_A, VERSION))
                    .isInstanceOfSatisfying(ApiException.class, ex -> assertThat(ex.getErrorCode())
                            .isEqualTo(CommonErrorCode.FORBIDDEN));
        }
    }

    @Nested
    class WhenTwoRequestsRaceWithTheSameKey {

        @Test
        void answersIdempotencyKeyInProgressWhenTheLedgerRejectsTheSecondDebit() {
            when(chargeOf10()).thenThrow(new DuplicateKeyException("ux_credit_ledger_debit_key"));

            assertThatThrownBy(() -> chargeCredit.execute(USER_A, 10, KEY, READING_OF_USER_A, VERSION))
                    .isInstanceOfSatisfying(ApiException.class, ex -> assertThat(ex.getErrorCode())
                            .isEqualTo(CommonErrorCode.IDEMPOTENCY_KEY_IN_PROGRESS));
        }
    }

    @Nested
    class WhenTheArgumentsAreInvalid {

        @Test
        void rejectsACostBelowOneToken() {
            assertThatThrownBy(() -> chargeCredit.execute(USER_A, 0, KEY, READING_OF_USER_A, VERSION))
                    .isInstanceOf(IllegalArgumentException.class);
            assertThatThrownBy(() -> chargeCredit.execute(USER_A, -5, KEY, READING_OF_USER_A, VERSION))
                    .isInstanceOf(IllegalArgumentException.class);
            verify(wallets, never()).charge(any(), anyLong(), any(), any(), any(), any());
        }

        @Test
        void rejectsABlankOrTooLongPriceVersion() {
            assertThatThrownBy(() -> chargeCredit.execute(USER_A, 10, KEY, READING_OF_USER_A, " "))
                    .isInstanceOf(IllegalArgumentException.class);
            assertThatThrownBy(() -> chargeCredit.execute(USER_A, 10, KEY, READING_OF_USER_A, "v".repeat(33)))
                    .isInstanceOf(IllegalArgumentException.class);
        }

        @Test
        void rejectsMissingArguments() {
            assertThatThrownBy(() -> chargeCredit.execute(null, 10, KEY, READING_OF_USER_A, VERSION))
                    .isInstanceOf(NullPointerException.class);
            assertThatThrownBy(() -> chargeCredit.execute(USER_A, 10, null, READING_OF_USER_A, VERSION))
                    .isInstanceOf(NullPointerException.class);
            assertThatThrownBy(() -> chargeCredit.execute(USER_A, 10, KEY, null, VERSION))
                    .isInstanceOf(NullPointerException.class);
            assertThatThrownBy(() -> chargeCredit.execute(USER_A, 10, KEY, READING_OF_USER_A, null))
                    .isInstanceOf(NullPointerException.class);
        }
    }
}
