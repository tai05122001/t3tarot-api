package vn.t3tarot.api.credit;

import java.util.Objects;

public record CreditRewardResult(CreditRewardOutcome outcome, long rewardedAmount, long balanceAfter, boolean replayed) {

    public CreditRewardResult {
        Objects.requireNonNull(outcome, "outcome");
    }

    public boolean isRewarded() {
        return outcome == CreditRewardOutcome.REWARDED;
    }
}
