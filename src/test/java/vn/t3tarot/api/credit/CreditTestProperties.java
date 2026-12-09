package vn.t3tarot.api.credit;

import vn.t3tarot.api.credit.shared.config.CreditProperties;

public final class CreditTestProperties {

    public static final String PRICE_VERSION = "2026-12-v1";

    private CreditTestProperties() {
    }

    public static CreditProperties defaults() {
        return new CreditProperties(7, 50, 7, PRICE_VERSION, new CreditProperties.Prices(10, 15, 20, 25), 5, 1, 3);
    }

    public static CreditProperties withPrices(long oneCard, long threeCard, long fiveCard, long sevenCard) {
        CreditProperties base = defaults();
        return new CreditProperties(
                base.cycleDays(),
                base.grantTokens(),
                base.maxInactiveDays(),
                base.priceVersion(),
                new CreditProperties.Prices(oneCard, threeCard, fiveCard, sevenCard),
                base.questionSurcharge(),
                base.minQuestions(),
                base.maxQuestions());
    }

    public static CreditProperties withQuestions(int minQuestions, int maxQuestions) {
        CreditProperties base = defaults();
        return new CreditProperties(
                base.cycleDays(),
                base.grantTokens(),
                base.maxInactiveDays(),
                base.priceVersion(),
                base.prices(),
                base.questionSurcharge(),
                minQuestions,
                maxQuestions);
    }

    public static CreditProperties withGrant(long grantTokens) {
        CreditProperties base = defaults();
        return new CreditProperties(
                base.cycleDays(),
                grantTokens,
                base.maxInactiveDays(),
                base.priceVersion(),
                base.prices(),
                base.questionSurcharge(),
                base.minQuestions(),
                base.maxQuestions());
    }
}
