package vn.t3tarot.api.credit.wallet.enumeration;

public enum WalletOperationStatus {
    SETTLED,
    CHARGED,
    ALREADY_CHARGED,
    INSUFFICIENT_BALANCE,
    REFUNDED,
    ALREADY_REFUNDED,
    NOT_CHARGED,
    REWARDED,
    ALREADY_REWARDED,
    ALREADY_CLAIMED,
    CAP_REACHED,
    IDEMPOTENCY_KEY_REUSED
}
