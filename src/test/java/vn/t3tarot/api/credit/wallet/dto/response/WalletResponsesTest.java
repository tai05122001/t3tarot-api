package vn.t3tarot.api.credit.wallet.dto.response;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import vn.t3tarot.api.credit.CreditTestProperties;
import vn.t3tarot.api.credit.PricedSpread;
import vn.t3tarot.api.credit.shared.policy.PricingPolicy;

class WalletResponsesTest {

    @Test
    void priceListCarriesEverySpreadInOrderWithItsCardCountAndCost() {
        PriceListResponse prices = PriceListResponse.from(new PricingPolicy(CreditTestProperties.defaults()));

        assertThat(prices.spreads())
                .containsExactly(
                        new SpreadPriceResponse(PricedSpread.ONE_CARD, 1, 10),
                        new SpreadPriceResponse(PricedSpread.THREE_CARD, 3, 15),
                        new SpreadPriceResponse(PricedSpread.FIVE_CARD, 5, 20),
                        new SpreadPriceResponse(PricedSpread.SEVEN_CARD, 7, 25));
        assertThat(prices.priceVersion()).isEqualTo(CreditTestProperties.PRICE_VERSION);
        assertThat(prices.questionSurcharge()).isEqualTo(5);
        assertThat(prices.minQuestions()).isEqualTo(1);
        assertThat(prices.maxQuestions()).isEqualTo(3);
    }

    @Test
    void priceListCopiesTheSpreadList() {
        List<SpreadPriceResponse> spreads = new ArrayList<>(List.of(new SpreadPriceResponse(PricedSpread.ONE_CARD, 1, 10)));
        PriceListResponse prices = new PriceListResponse("v1", spreads, 5, 1, 3);

        spreads.clear();

        assertThat(prices.spreads()).hasSize(1);
        assertThatThrownBy(() -> prices.spreads().clear()).isInstanceOf(UnsupportedOperationException.class);
    }
}
