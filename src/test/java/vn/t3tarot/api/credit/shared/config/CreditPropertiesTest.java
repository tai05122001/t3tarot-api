package vn.t3tarot.api.credit.shared.config;

import static org.assertj.core.api.Assertions.assertThat;

import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import java.util.Set;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;
import vn.t3tarot.api.credit.CreditTestProperties;

class CreditPropertiesTest {

    private final Validator validator = Validation.buildDefaultValidatorFactory().getValidator();

    private Set<String> violatedProperties(CreditProperties properties) {
        return validator.validate(properties).stream()
                .map(ConstraintViolation::getPropertyPath)
                .map(Object::toString)
                .collect(Collectors.toSet());
    }

    private static CreditProperties with(int cycleDays, long grantTokens, int maxInactiveDays, long surcharge) {
        CreditProperties base = CreditTestProperties.defaults();
        return new CreditProperties(
                cycleDays,
                grantTokens,
                maxInactiveDays,
                base.priceVersion(),
                base.prices(),
                surcharge,
                base.minQuestions(),
                base.maxQuestions());
    }

    @Test
    void acceptsTheDefaultConfiguration() {
        assertThat(validator.validate(CreditTestProperties.defaults())).isEmpty();
    }

    @Test
    void rejectsPricesThatDoNotGrowWithTheNumberOfCards() {
        assertThat(violatedProperties(CreditTestProperties.withPrices(10, 15, 15, 25)))
                .containsExactly("prices.strictlyIncreasing");
        assertThat(violatedProperties(CreditTestProperties.withPrices(20, 15, 25, 30)))
                .containsExactly("prices.strictlyIncreasing");
    }

    @Test
    void rejectsACheapestSpreadThatCostsMoreThanOneGrant() {
        assertThat(violatedProperties(CreditTestProperties.withGrant(9))).containsExactly("cheapestSpreadWithinGrant");
    }

    @Test
    void acceptsAGrantEqualToTheCheapestSpread() {
        assertThat(validator.validate(CreditTestProperties.withGrant(10))).isEmpty();
    }

    @Test
    void rejectsAMinimumQuestionCountAboveTheMaximum() {
        assertThat(violatedProperties(CreditTestProperties.withQuestions(3, 2))).containsExactly("questionRangeOrdered");
    }

    @Test
    void rejectsNonPositiveCycleAndGrant() {
        assertThat(violatedProperties(with(0, 50, 7, 5))).contains("cycleDays");
        assertThat(violatedProperties(with(7, 0, 7, 5))).contains("grantTokens");
    }

    @Test
    void rejectsNegativeInactivityAndSurcharge() {
        assertThat(violatedProperties(with(7, 50, -1, 5))).containsExactly("maxInactiveDays");
        assertThat(violatedProperties(with(7, 50, 7, -1))).containsExactly("questionSurcharge");
    }

    @Test
    void rejectsPricesBelowOneToken() {
        assertThat(violatedProperties(CreditTestProperties.withPrices(0, 15, 20, 25)))
                .contains("prices.oneCard");
    }

    @Test
    void reportsTheCheapestPrice() {
        assertThat(new CreditProperties.Prices(10, 15, 20, 25).cheapest()).isEqualTo(10);
        assertThat(new CreditProperties.Prices(30, 15, 20, 25).cheapest()).isEqualTo(15);
    }
}
