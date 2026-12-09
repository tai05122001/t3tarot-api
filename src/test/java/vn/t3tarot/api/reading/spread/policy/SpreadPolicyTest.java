package vn.t3tarot.api.reading.spread.policy;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import vn.t3tarot.api.common.error.ApiException;
import vn.t3tarot.api.credit.PricedSpread;
import vn.t3tarot.api.reading.history.enumeration.CardPosition;
import vn.t3tarot.api.reading.history.enumeration.SpreadType;

class SpreadPolicyTest {

    private static final String PICKED_INVALID = "error.spread.picked_invalid";

    @Nested
    class Layouts {

        @ParameterizedTest
        @EnumSource(SpreadType.class)
        void hasAsManyPositionsAsTheCreditModulePricesCardsFor(SpreadType spreadType) {
            assertThat(SpreadPolicy.positionsOf(spreadType))
                    .hasSize(SpreadPolicy.pricedSpreadOf(spreadType).cardCount())
                    .doesNotHaveDuplicates()
                    .hasSizeLessThanOrEqualTo(SpreadPolicy.MAX_CARDS);
        }

        @ParameterizedTest
        @EnumSource(SpreadType.class)
        void mapsEverySpreadTypeToTheSamePricedSpread(SpreadType spreadType) {
            assertThat(SpreadPolicy.pricedSpreadOf(spreadType).name()).isEqualTo(spreadType.name());
            assertThat(Arrays.stream(PricedSpread.values()).map(Enum::name))
                    .containsExactlyInAnyOrderElementsOf(
                            Arrays.stream(SpreadType.values()).map(Enum::name).toList());
        }

        @Test
        void usesTheNamedPositionsOfTheErdForThreeAndFiveCards() {
            assertThat(SpreadPolicy.positionsOf(SpreadType.THREE_CARD))
                    .containsExactly(CardPosition.PAST, CardPosition.PRESENT, CardPosition.FUTURE);
            assertThat(SpreadPolicy.positionsOf(SpreadType.FIVE_CARD))
                    .containsExactly(
                            CardPosition.PAST,
                            CardPosition.PRESENT,
                            CardPosition.NEAR_FUTURE,
                            CardPosition.ADVICE,
                            CardPosition.OUTCOME);
        }

        @Test
        void usesNeutralOrderedPositionsForOneAndSevenCards() {
            assertThat(SpreadPolicy.positionsOf(SpreadType.ONE_CARD)).containsExactly(CardPosition.POSITION_1);
            assertThat(SpreadPolicy.positionsOf(SpreadType.SEVEN_CARD))
                    .containsExactly(
                            CardPosition.POSITION_1,
                            CardPosition.POSITION_2,
                            CardPosition.POSITION_3,
                            CardPosition.POSITION_4,
                            CardPosition.POSITION_5,
                            CardPosition.POSITION_6,
                            CardPosition.POSITION_7);
        }
    }

    @Nested
    class PickedPositions {

        private void assertRejected(List<Integer> picked, int cardCount) {
            assertThatThrownBy(() -> SpreadPolicy.requirePicked(picked, cardCount))
                    .isInstanceOfSatisfying(ApiException.class, ex -> assertThat(ex.getErrorCode().code())
                            .isEqualTo(PICKED_INVALID));
        }

        @Test
        void acceptsDistinctIndexesInsideTheDeckIncludingBothEnds() {
            assertThatCode(() -> SpreadPolicy.requirePicked(List.of(0, 77, 40), 3)).doesNotThrowAnyException();
        }

        @Test
        void acceptsAFullSevenCardPick() {
            List<Integer> picked = new ArrayList<>(List.of(1, 2, 3, 4, 5, 6, 7));

            assertThatCode(() -> SpreadPolicy.requirePicked(picked, 7)).doesNotThrowAnyException();
        }

        @Test
        void rejectsTooFewIndexes() {
            assertRejected(List.of(1, 2), 3);
        }

        @Test
        void rejectsTooManyIndexes() {
            assertRejected(List.of(1, 2, 3, 4), 3);
        }

        @Test
        void rejectsNullList() {
            assertRejected(null, 3);
        }

        @Test
        void rejectsDuplicatedIndexes() {
            assertRejected(List.of(5, 9, 5), 3);
        }

        @Test
        void rejectsNegativeIndex() {
            assertRejected(List.of(-1, 2, 3), 3);
        }

        @Test
        void rejectsIndexPastTheLastCard() {
            assertRejected(List.of(1, 2, 78), 3);
        }

        @Test
        void rejectsNullElement() {
            assertRejected(Arrays.asList(1, null, 3), 3);
        }
    }
}
