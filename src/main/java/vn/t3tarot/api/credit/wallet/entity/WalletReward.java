package vn.t3tarot.api.credit.wallet.entity;

import vn.t3tarot.api.credit.wallet.enumeration.WalletOperationStatus;

public record WalletReward(WalletOperationStatus status, long rewardedAmount, long balanceAfter) {
}
