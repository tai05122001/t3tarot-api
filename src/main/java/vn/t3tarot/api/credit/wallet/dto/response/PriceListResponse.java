package vn.t3tarot.api.credit.wallet.dto.response;

import java.util.Arrays;
import java.util.List;
import vn.t3tarot.api.credit.PricedSpread;
import vn.t3tarot.api.credit.shared.policy.PricingPolicy;

public record PriceListResponse(
        String priceVersion,
        List<SpreadPriceResponse> spreads,
        long questionSurcharge,
        int minQuestions,
        int maxQuestions) {

    public PriceListResponse {
        spreads = List.copyOf(spreads);
    }

    public static PriceListResponse from(PricingPolicy policy) {
        List<SpreadPriceResponse> spreads = Arrays.stream(PricedSpread.values())
                .map(spread -> new SpreadPriceResponse(spread, spread.cardCount(), policy.baseCost(spread)))
                .toList();
        return new PriceListResponse(
                policy.priceVersion(),
                spreads,
                policy.questionSurcharge(),
                policy.minQuestions(),
                policy.maxQuestions());
    }
}
