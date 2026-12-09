package vn.t3tarot.api.credit;

import java.util.UUID;
import vn.t3tarot.api.common.idempotency.IdempotencyKey;

public interface CreditApi {

    PriceQuote quote(PricedSpread spread, int questionLimit);

    CreditChargeResult charge(UUID userId, long cost, IdempotencyKey idempotencyKey, UUID readingId, String priceVersion);

    CreditRefundResult refund(UUID userId, UUID readingId, IdempotencyKey chargeKey);

    void recordActivity(UUID userId);
}
