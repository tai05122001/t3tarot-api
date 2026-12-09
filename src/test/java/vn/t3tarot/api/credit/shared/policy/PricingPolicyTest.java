package vn.t3tarot.api.credit.shared.policy;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import vn.t3tarot.api.common.error.ApiException;
import vn.t3tarot.api.credit.CreditTestProperties;
import vn.t3tarot.api.credit.PriceQuote;
import vn.t3tarot.api.credit.PricedSpread;
import vn.t3tarot.api.credit.shared.enumeration.CreditErrorCode;

class PricingPolicyTest {

    private final PricingPolicy policy = new PricingPolicy(CreditTestProperties.defaults());

    @ParameterizedTest
    @CsvSource({
        "ONE_CARD, 1, 10",
        "ONE_CARD, 2, 15",
        "ONE_CARD, 3, 20",
        "THREE_CARD, 1, 15",
        "THREE_CARD, 3, 25",
        "FIVE_CARD, 1, 20",
        "FIVE_CARD, 2, 25",
        "SEVEN_CARD, 1, 25",
        "SEVEN_CARD, 3, 35"
    })
    void chargesTheBasePriceOfTheSpreadPlusTheSurchargeForEveryQuestionAfterTheFirst(
            PricedSpread spread, int questionLimit, long expectedCost) {
        PriceQuote quote = policy.quote(spread, questionLimit);

        assertThat(quote.cost()).isEqualTo(expectedCost);
        assertThat(quote.priceVersion()).isEqualTo(CreditTestProperties.PRICE_VERSION);
    }

    @ParameterizedTest
    @ValueSource(ints = {-1, 0, 4, 100})
    void rejectsAQuestionLimitOutsideTheConfiguredRange(int questionLimit) {
        assertThatThrownBy(() -> policy.quote(PricedSpread.THREE_CARD, questionLimit))
                .isInstanceOfSatisfying(ApiException.class, ex -> assertThat(ex.getErrorCode())
                        .isEqualTo(CreditErrorCode.QUESTION_LIMIT_OUT_OF_RANGE));
    }

    @Test
    void followsAWiderConfiguredQuestionRange() {
        PricingPolicy wider = new PricingPolicy(CreditTestProperties.withQuestions(1, 5));

        assertThat(wider.quote(PricedSpread.ONE_CARD, 5).cost()).isEqualTo(30);
    }

    @Test
    void exposesTheConfiguredPriceTable() {
        assertThat(policy.baseCost(PricedSpread.ONE_CARD)).isEqualTo(10);
        assertThat(policy.baseCost(PricedSpread.THREE_CARD)).isEqualTo(15);
        assertThat(policy.baseCost(PricedSpread.FIVE_CARD)).isEqualTo(20);
        assertThat(policy.baseCost(PricedSpread.SEVEN_CARD)).isEqualTo(25);
        assertThat(policy.questionSurcharge()).isEqualTo(5);
        assertThat(policy.minQuestions()).isEqualTo(1);
        assertThat(policy.maxQuestions()).isEqualTo(3);
        assertThat(policy.priceVersion()).isEqualTo(CreditTestProperties.PRICE_VERSION);
    }

    @Test
    void cardCountsMatchTheSpreadNames() {
        assertThat(PricedSpread.ONE_CARD.cardCount()).isEqualTo(1);
        assertThat(PricedSpread.THREE_CARD.cardCount()).isEqualTo(3);
        assertThat(PricedSpread.FIVE_CARD.cardCount()).isEqualTo(5);
        assertThat(PricedSpread.SEVEN_CARD.cardCount()).isEqualTo(7);
    }
}
