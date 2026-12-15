package vn.t3tarot.api.credit;

import java.util.Objects;

public record CreditRefundResult(CreditRefundOutcome outcome, long freeBalance, long paidBalance) {

    public CreditRefundResult {
        Objects.requireNonNull(outcome, "outcome");
    }

    public long totalBalance() {
        return freeBalance + paidBalance;
    }

    public boolean isRefunded() {
        return outcome == CreditRefundOutcome.REFUNDED;
    }
}
