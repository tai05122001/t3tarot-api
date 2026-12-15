package vn.t3tarot.api.credit.wallet.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static vn.t3tarot.api.credit.wallet.service.WalletServiceTestSupport.KEY;
import static vn.t3tarot.api.credit.wallet.service.WalletServiceTestSupport.LAST_MILLI_OF_DAY;
import static vn.t3tarot.api.credit.wallet.service.WalletServiceTestSupport.READING_OF_USER_A;
import static vn.t3tarot.api.credit.wallet.service.WalletServiceTestSupport.USER_A;
import static vn.t3tarot.api.credit.wallet.service.WalletServiceTestSupport.operation;
import static vn.t3tarot.api.credit.wallet.service.WalletServiceTestSupport.rulesFactoryAt;

import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DuplicateKeyException;
import vn.t3tarot.api.common.constant.CommonErrorCode;
import vn.t3tarot.api.common.error.ApiException;
import vn.t3tarot.api.credit.CreditRefundOutcome;
import vn.t3tarot.api.credit.CreditRefundResult;
import vn.t3tarot.api.credit.wallet.entity.SettlementRules;
import vn.t3tarot.api.credit.wallet.entity.WalletOperation;
import vn.t3tarot.api.credit.wallet.enumeration.WalletOperationStatus;
import vn.t3tarot.api.credit.wallet.repository.CreditWalletHotPathRepository;

class RefundCreditTest {

    private final CreditWalletHotPathRepository wallets = mock(CreditWalletHotPathRepository.class);
    private final RefundCredit refundCredit = new RefundCredit(rulesFactoryAt(LAST_MILLI_OF_DAY), wallets);

    private Optional<WalletOperation> refundCall() {
        return wallets.refund(eq(USER_A), eq(READING_OF_USER_A), eq(KEY.value()), any(SettlementRules.class));
    }

    private void stubRefund(Optional<WalletOperation> result) {
        when(refundCall()).thenReturn(result);
    }

    @Test
    void reportsRefundedWithTheRestoredBalances() {
        stubRefund(Optional.of(operation(WalletOperationStatus.REFUNDED, 50, 0)));

        CreditRefundResult result = refundCredit.execute(USER_A, READING_OF_USER_A, KEY);

        assertThat(result.outcome()).isEqualTo(CreditRefundOutcome.REFUNDED);
        assertThat(result.isRefunded()).isTrue();
        assertThat(result.totalBalance()).isEqualTo(50);
    }

    @Test
    void reportsASecondRefundAsAlreadyRefunded() {
        stubRefund(Optional.of(operation(WalletOperationStatus.ALREADY_REFUNDED, 50, 0)));

        CreditRefundResult result = refundCredit.execute(USER_A, READING_OF_USER_A, KEY);

        assertThat(result.outcome()).isEqualTo(CreditRefundOutcome.ALREADY_REFUNDED);
        assertThat(result.isRefunded()).isFalse();
    }

    @Test
    void reportsNotChargedWhenThereIsNothingToRefund() {
        stubRefund(Optional.of(operation(WalletOperationStatus.NOT_CHARGED, 50, 0)));

        assertThat(refundCredit.execute(USER_A, READING_OF_USER_A, KEY).outcome())
                .isEqualTo(CreditRefundOutcome.NOT_CHARGED);
    }

    @Test
    void reportsNotChargedWhenTheUserHasNoWallet() {
        stubRefund(Optional.empty());

        CreditRefundResult result = refundCredit.execute(USER_A, READING_OF_USER_A, KEY);

        assertThat(result.outcome()).isEqualTo(CreditRefundOutcome.NOT_CHARGED);
        assertThat(result.totalBalance()).isZero();
    }

    @Test
    void answersIdempotencyKeyInProgressWhenTheLedgerRejectsTheSecondRefund() {
        when(refundCall()).thenThrow(new DuplicateKeyException("ux_credit_ledger_refund_key"));

        assertThatThrownBy(() -> refundCredit.execute(USER_A, READING_OF_USER_A, KEY))
                .isInstanceOfSatisfying(ApiException.class, ex -> assertThat(ex.getErrorCode())
                        .isEqualTo(CommonErrorCode.IDEMPOTENCY_KEY_IN_PROGRESS));
    }

    @Test
    void refusesAStatusThatIsNotARefundStatus() {
        stubRefund(Optional.of(operation(WalletOperationStatus.CHARGED, 50, 0)));

        assertThatThrownBy(() -> refundCredit.execute(USER_A, READING_OF_USER_A, KEY))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void rejectsMissingArguments() {
        assertThatThrownBy(() -> refundCredit.execute(null, READING_OF_USER_A, KEY))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> refundCredit.execute(USER_A, null, KEY)).isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> refundCredit.execute(USER_A, READING_OF_USER_A, null))
                .isInstanceOf(NullPointerException.class);
    }
}
