package vn.t3tarot.api.credit.shared.policy;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import vn.t3tarot.api.common.error.ApiException;
import vn.t3tarot.api.credit.PriceQuote;
import vn.t3tarot.api.credit.PricedSpread;
import vn.t3tarot.api.credit.shared.config.CreditProperties;
import vn.t3tarot.api.credit.shared.enumeration.CreditErrorCode;

@Component
@RequiredArgsConstructor
public class PricingPolicy {

    private final CreditProperties properties;

    public PriceQuote quote(PricedSpread spread, int questionLimit) {
        if (questionLimit < properties.minQuestions() || questionLimit > properties.maxQuestions()) {
            throw new ApiException(CreditErrorCode.QUESTION_LIMIT_OUT_OF_RANGE);
        }
        long cost = baseCost(spread) + properties.questionSurcharge() * (questionLimit - 1L);
        return new PriceQuote(cost, properties.priceVersion());
    }

    public String priceVersion() {
        return properties.priceVersion();
    }

    public long questionSurcharge() {
        return properties.questionSurcharge();
    }

    public int minQuestions() {
        return properties.minQuestions();
    }

    public int maxQuestions() {
        return properties.maxQuestions();
    }

    public long baseCost(PricedSpread spread) {
        CreditProperties.Prices prices = properties.prices();
        return switch (spread) {
            case ONE_CARD -> prices.oneCard();
            case THREE_CARD -> prices.threeCard();
            case FIVE_CARD -> prices.fiveCard();
            case SEVEN_CARD -> prices.sevenCard();
        };
    }
}
