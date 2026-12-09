package vn.t3tarot.api.credit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import vn.t3tarot.api.common.error.ApiException;
import vn.t3tarot.api.credit.shared.enumeration.CreditErrorCode;

class CreditResultsTest {

    @Test
    void chargeResultSumsTheTwoBalances() {
        assertThat(new CreditChargeResult(CreditChargeOutcome.CHARGED, 30, 12).totalBalance()).isEqualTo(42);
    }

    @Test
    void requireChargedReturnsTheResultWhenTheChargeWentThroughOrWasReplayed() {
        CreditChargeResult charged = new CreditChargeResult(CreditChargeOutcome.CHARGED, 40, 0);
        CreditChargeResult replayed = new CreditChargeResult(CreditChargeOutcome.ALREADY_CHARGED, 40, 0);

        assertThat(charged.requireCharged()).isSameAs(charged);
        assertThat(replayed.requireCharged()).isSameAs(replayed);
    }

    @Test
    void requireChargedThrowsInsufficientBalanceWhenTheWalletCannotPay() {
        CreditChargeResult insufficient = new CreditChargeResult(CreditChargeOutcome.INSUFFICIENT_BALANCE, 5, 0);

        assertThatThrownBy(insufficient::requireCharged)
                .isInstanceOfSatisfying(ApiException.class, ex -> assertThat(ex.getErrorCode())
                        .isEqualTo(CreditErrorCode.INSUFFICIENT_BALANCE));
    }

    @Test
    void refundResultSumsTheTwoBalancesAndKnowsWhenItRefunded() {
        CreditRefundResult refunded = new CreditRefundResult(CreditRefundOutcome.REFUNDED, 30, 12);

        assertThat(refunded.totalBalance()).isEqualTo(42);
        assertThat(refunded.isRefunded()).isTrue();
        assertThat(new CreditRefundResult(CreditRefundOutcome.NOT_CHARGED, 0, 0).isRefunded()).isFalse();
    }

    @Test
    void resultsRejectAMissingOutcome() {
        assertThatThrownBy(() -> new CreditChargeResult(null, 0, 0)).isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> new CreditRefundResult(null, 0, 0)).isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> new PriceQuote(10, null)).isInstanceOf(NullPointerException.class);
    }
}
