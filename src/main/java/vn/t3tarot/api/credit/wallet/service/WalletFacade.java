package vn.t3tarot.api.credit.wallet.service;

import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import vn.t3tarot.api.common.idempotency.IdempotencyKey;
import vn.t3tarot.api.credit.CreditApi;
import vn.t3tarot.api.credit.CreditChargeResult;
import vn.t3tarot.api.credit.CreditRefundResult;
import vn.t3tarot.api.credit.CreditRewardResult;
import vn.t3tarot.api.credit.PriceQuote;
import vn.t3tarot.api.credit.PricedSpread;
import vn.t3tarot.api.credit.RewardCap;
import vn.t3tarot.api.credit.shared.policy.PricingPolicy;
import vn.t3tarot.api.credit.wallet.dto.response.WalletResponse;

@Slf4j
@Service
@RequiredArgsConstructor
public class WalletFacade implements CreditApi {

    private final ViewWallet viewWallet;
    private final ChargeCredit chargeCredit;
    private final RefundCredit refundCredit;
    private final RewardCredit rewardCredit;
    private final RecordUserActivity recordUserActivity;
    private final PricingPolicy pricingPolicy;

    public WalletResponse view(UUID userId) {
        return viewWallet.execute(userId);
    }

    @Override
    public PriceQuote quote(PricedSpread spread, int questionLimit) {
        return pricingPolicy.quote(spread, questionLimit);
    }

    @Override
    public CreditChargeResult charge(
            UUID userId, long cost, IdempotencyKey idempotencyKey, UUID readingId, String priceVersion) {
        CreditChargeResult result = chargeCredit.execute(userId, cost, idempotencyKey, readingId, priceVersion);
        log.info("credit.charge userId={} readingId={} outcome={}", userId, readingId, result.outcome());
        return result;
    }

    @Override
    public CreditRefundResult refund(UUID userId, UUID readingId, IdempotencyKey chargeKey) {
        CreditRefundResult result = refundCredit.execute(userId, readingId, chargeKey);
        log.info("credit.refund userId={} readingId={} outcome={}", userId, readingId, result.outcome());
        return result;
    }

    @Override
    public CreditRewardResult reward(
            UUID userId, long amount, String sourceRef, IdempotencyKey idempotencyKey, RewardCap cap) {
        CreditRewardResult result = rewardCredit.execute(userId, amount, sourceRef, idempotencyKey, cap);
        log.info("credit.reward userId={} outcome={} replayed={}", userId, result.outcome(), result.replayed());
        return result;
    }

    @Override
    public void recordActivity(UUID userId) {
        recordUserActivity.execute(userId);
    }
}
