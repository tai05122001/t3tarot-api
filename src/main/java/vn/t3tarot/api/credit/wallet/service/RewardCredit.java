package vn.t3tarot.api.credit.wallet.service;

import java.util.Objects;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import vn.t3tarot.api.common.constant.CommonErrorCode;
import vn.t3tarot.api.common.error.ApiException;
import vn.t3tarot.api.common.idempotency.IdempotencyKey;
import vn.t3tarot.api.credit.CreditRewardOutcome;
import vn.t3tarot.api.credit.CreditRewardResult;
import vn.t3tarot.api.credit.RewardCap;
import vn.t3tarot.api.credit.wallet.entity.SettlementRules;
import vn.t3tarot.api.credit.wallet.entity.WalletReward;
import vn.t3tarot.api.credit.wallet.enumeration.WalletOperationStatus;
import vn.t3tarot.api.credit.wallet.repository.CreditWalletHotPathRepository;

@Component
@RequiredArgsConstructor
@Transactional
class RewardCredit {

    private static final int MAX_SOURCE_REF_LENGTH = 64;

    private final SettlementRulesFactory rulesFactory;
    private final WalletCreation walletCreation;
    private final CreditWalletHotPathRepository wallets;

    CreditRewardResult execute(
            UUID userId, long amount, String sourceRef, IdempotencyKey idempotencyKey, RewardCap cap) {
        requireValid(userId, amount, sourceRef, idempotencyKey, cap);
        SettlementRules rules = rulesFactory.current();
        WalletReward reward;
        try {
            reward = walletCreation
                    .runCreatingIfAbsent(userId, rules, () -> wallets.reward(
                            userId, amount, sourceRef, idempotencyKey.value(), cap, rules))
                    .orElseThrow(() -> new ApiException(CommonErrorCode.FORBIDDEN));
        } catch (DuplicateKeyException ex) {
            throw new ApiException(
                    CommonErrorCode.IDEMPOTENCY_KEY_IN_PROGRESS, "concurrent reward on the same key or source", ex);
        }
        return resultOf(reward);
    }

    private static void requireValid(
            UUID userId, long amount, String sourceRef, IdempotencyKey idempotencyKey, RewardCap cap) {
        Objects.requireNonNull(userId, "userId");
        Objects.requireNonNull(sourceRef, "sourceRef");
        Objects.requireNonNull(idempotencyKey, "idempotencyKey");
        Objects.requireNonNull(cap, "cap");
        if (amount < 1) {
            throw new IllegalArgumentException("amount must be positive");
        }
        if (sourceRef.isBlank() || sourceRef.length() > MAX_SOURCE_REF_LENGTH) {
            throw new IllegalArgumentException("sourceRef length is out of range");
        }
    }

    private static CreditRewardResult resultOf(WalletReward reward) {
        WalletOperationStatus status = reward.status();
        return switch (status) {
            case REWARDED -> answer(CreditRewardOutcome.REWARDED, reward, false);
            case ALREADY_REWARDED -> answer(CreditRewardOutcome.REWARDED, reward, true);
            case ALREADY_CLAIMED -> answer(CreditRewardOutcome.ALREADY_CLAIMED, reward, false);
            case CAP_REACHED -> answer(CreditRewardOutcome.CAP_REACHED, reward, false);
            case IDEMPOTENCY_KEY_REUSED -> answer(CreditRewardOutcome.IDEMPOTENCY_KEY_REUSED, reward, false);
            default -> throw new IllegalStateException("unexpected reward status " + status);
        };
    }

    private static CreditRewardResult answer(CreditRewardOutcome outcome, WalletReward reward, boolean replayed) {
        return new CreditRewardResult(outcome, reward.rewardedAmount(), reward.balanceAfter(), replayed);
    }
}
