package vn.t3tarot.api.credit.wallet.service;

import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import vn.t3tarot.api.common.constant.CommonErrorCode;
import vn.t3tarot.api.common.error.ApiException;
import vn.t3tarot.api.common.idempotency.IdempotencyKey;
import vn.t3tarot.api.credit.CreditRefundOutcome;
import vn.t3tarot.api.credit.CreditRefundResult;
import vn.t3tarot.api.credit.wallet.entity.WalletOperation;
import vn.t3tarot.api.credit.wallet.enumeration.WalletOperationStatus;
import vn.t3tarot.api.credit.wallet.repository.CreditWalletHotPathRepository;

@Component
@RequiredArgsConstructor
@Transactional
class RefundCredit {

    private final SettlementRulesFactory rulesFactory;
    private final CreditWalletHotPathRepository wallets;

    CreditRefundResult execute(UUID userId, UUID readingId, IdempotencyKey chargeKey) {
        Objects.requireNonNull(userId, "userId");
        Objects.requireNonNull(readingId, "readingId");
        Objects.requireNonNull(chargeKey, "chargeKey");
        Optional<WalletOperation> operation;
        try {
            operation = wallets.refund(userId, readingId, chargeKey.value(), rulesFactory.current());
        } catch (DuplicateKeyException ex) {
            throw new ApiException(
                    CommonErrorCode.IDEMPOTENCY_KEY_IN_PROGRESS, "concurrent refund of the same charge", ex);
        }
        return operation
                .map(result -> new CreditRefundResult(
                        outcomeOf(result.status()), result.freeBalance(), result.paidBalance()))
                .orElseGet(() -> new CreditRefundResult(CreditRefundOutcome.NOT_CHARGED, 0, 0));
    }

    private static CreditRefundOutcome outcomeOf(WalletOperationStatus status) {
        return switch (status) {
            case REFUNDED -> CreditRefundOutcome.REFUNDED;
            case ALREADY_REFUNDED -> CreditRefundOutcome.ALREADY_REFUNDED;
            case NOT_CHARGED -> CreditRefundOutcome.NOT_CHARGED;
            default -> throw new IllegalStateException("unexpected refund status " + status);
        };
    }
}
