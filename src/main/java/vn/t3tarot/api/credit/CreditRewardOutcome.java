package vn.t3tarot.api.credit;

public enum CreditRewardOutcome {
    REWARDED,
    ALREADY_CLAIMED,
    CAP_REACHED,
    IDEMPOTENCY_KEY_REUSED
}
