package vn.t3tarot.api.credit;

import java.util.Objects;
import vn.t3tarot.api.common.error.ApiException;
import vn.t3tarot.api.credit.shared.enumeration.CreditErrorCode;

public record CreditChargeResult(CreditChargeOutcome outcome, long freeBalance, long paidBalance) {

    public CreditChargeResult {
        Objects.requireNonNull(outcome, "outcome");
    }

    public long totalBalance() {
        return freeBalance + paidBalance;
    }

    public boolean isCharged() {
        return outcome != CreditChargeOutcome.INSUFFICIENT_BALANCE;
    }

    public CreditChargeResult requireCharged() {
        if (!isCharged()) {
            throw new ApiException(CreditErrorCode.INSUFFICIENT_BALANCE);
        }
        return this;
    }
}
