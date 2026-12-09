package vn.t3tarot.api.credit.wallet.entity;

import java.time.LocalDate;
import vn.t3tarot.api.credit.wallet.enumeration.WalletOperationStatus;

public record WalletOperation(
        WalletOperationStatus status, long freeBalance, long paidBalance, int cycleNo, LocalDate cycleStart) {

    public long totalBalance() {
        return freeBalance + paidBalance;
    }
}
