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
import vn.t3tarot.api.credit.CreditChargeOutcome;
import vn.t3tarot.api.credit.CreditChargeResult;
import vn.t3tarot.api.credit.wallet.entity.SettlementRules;
import vn.t3tarot.api.credit.wallet.entity.WalletOperation;
import vn.t3tarot.api.credit.wallet.enumeration.WalletOperationStatus;
import vn.t3tarot.api.credit.wallet.repository.CreditWalletHotPathRepository;

@Component
@RequiredArgsConstructor
@Transactional
class ChargeCredit {

    private static final int MAX_PRICE_VERSION_LENGTH = 32;

    private final SettlementRulesFactory rulesFactory;
    private final WalletCreation walletCreation;
    private final CreditWalletHotPathRepository wallets;

    CreditChargeResult execute(
            UUID userId, long cost, IdempotencyKey idempotencyKey, UUID readingId, String priceVersion) {
        requireValid(userId, cost, idempotencyKey, readingId, priceVersion);
        SettlementRules rules = rulesFactory.current();
        WalletOperation operation;
        try {
            operation = walletCreation
                    .runCreatingIfAbsent(userId, rules, () -> wallets.charge(
                            userId, cost, idempotencyKey.value(), readingId, priceVersion, rules))
                    .orElseThrow(() -> new ApiException(CommonErrorCode.FORBIDDEN));
        } catch (DuplicateKeyException ex) {
            throw new ApiException(
                    CommonErrorCode.IDEMPOTENCY_KEY_IN_PROGRESS, "concurrent charge with the same key", ex);
        }
        return new CreditChargeResult(outcomeOf(operation.status()), operation.freeBalance(), operation.paidBalance());
    }

    private static void requireValid(
            UUID userId, long cost, IdempotencyKey idempotencyKey, UUID readingId, String priceVersion) {
        Objects.requireNonNull(userId, "userId");
        Objects.requireNonNull(idempotencyKey, "idempotencyKey");
        Objects.requireNonNull(readingId, "readingId");
        Objects.requireNonNull(priceVersion, "priceVersion");
        if (cost < 1) {
            throw new IllegalArgumentException("cost must be positive");
        }
        if (priceVersion.isBlank() || priceVersion.length() > MAX_PRICE_VERSION_LENGTH) {
            throw new IllegalArgumentException("priceVersion length is out of range");
        }
    }

    private static CreditChargeOutcome outcomeOf(WalletOperationStatus status) {
        return switch (status) {
            case CHARGED -> CreditChargeOutcome.CHARGED;
            case ALREADY_CHARGED -> CreditChargeOutcome.ALREADY_CHARGED;
            case INSUFFICIENT_BALANCE -> CreditChargeOutcome.INSUFFICIENT_BALANCE;
            default -> throw new IllegalStateException("unexpected charge status " + status);
        };
    }
}
