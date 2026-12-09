package vn.t3tarot.api.credit.shared.config;

import jakarta.validation.Valid;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.validation.annotation.Validated;

@Validated
@ConfigurationProperties("t3tarot.credit")
public record CreditProperties(
        @DefaultValue("7") @Min(1) int cycleDays,
        @DefaultValue("50") @Min(1) long grantTokens,
        @DefaultValue("7") @Min(0) int maxInactiveDays,
        @NotBlank @Size(max = 32) @DefaultValue("2026-12-v1") String priceVersion,
        @NotNull @DefaultValue @Valid Prices prices,
        @DefaultValue("5") @Min(0) long questionSurcharge,
        @DefaultValue("1") @Min(1) int minQuestions,
        @DefaultValue("3") @Min(1) int maxQuestions) {

    @AssertTrue
    public boolean isQuestionRangeOrdered() {
        return minQuestions <= maxQuestions;
    }

    @AssertTrue
    public boolean isCheapestSpreadWithinGrant() {
        return prices == null || prices.cheapest() <= grantTokens;
    }

    public record Prices(
            @DefaultValue("10") @Min(1) long oneCard,
            @DefaultValue("15") @Min(1) long threeCard,
            @DefaultValue("20") @Min(1) long fiveCard,
            @DefaultValue("25") @Min(1) long sevenCard) {

        @AssertTrue
        public boolean isStrictlyIncreasing() {
            return oneCard < threeCard && threeCard < fiveCard && fiveCard < sevenCard;
        }

        public long cheapest() {
            return Math.min(Math.min(oneCard, threeCard), Math.min(fiveCard, sevenCard));
        }
    }
}
