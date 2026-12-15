package vn.t3tarot.api.reading.spread.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import vn.t3tarot.api.common.error.ApiException;
import vn.t3tarot.api.reading.history.enumeration.CardPosition;
import vn.t3tarot.api.reading.history.enumeration.SpreadType;
import vn.t3tarot.api.reading.shared.enumeration.ReversalMode;
import vn.t3tarot.api.reading.spread.entity.SpreadCard;
import vn.t3tarot.api.reading.spread.policy.SpreadPolicy;

class SpreadDrawerTest {

    private static final int SAMPLE_SIZE = 40_000;
    private static final int DECK_SIZE = SpreadPolicy.DECK_SIZE;
    private static final double EXPECTED_REVERSED_RATIO = 0.5;
    private static final double TOLERANCE = 0.03;
    private static final double CHI_SQUARE_CRITICAL_77_DF_AT_1E_7 = 150.0;
    private static final List<CardPosition> THREE_POSITIONS = SpreadPolicy.positionsOf(SpreadType.THREE_CARD);

    @Nested
    class WithTheRealRandomSource {

        private final SpreadDrawer drawer = new SpreadDrawer(new SecureRandom());

        @Test
        void drawsDistinctCardsInsideTheDeckForAFullSevenCardSpread() {
            List<Integer> picked = List.of(0, 11, 22, 33, 44, 55, 77);

            for (int round = 0; round < 500; round++) {
                List<SpreadCard> cards = drawer.draw(
                        ReversalMode.BLOCKED, picked, SpreadPolicy.positionsOf(SpreadType.SEVEN_CARD));

                assertThat(cards).hasSize(7);
                assertThat(cards.stream().map(SpreadCard::cardId).collect(Collectors.toSet()))
                        .hasSize(7)
                        .allMatch(id -> id >= 0 && id < DECK_SIZE);
            }
        }

        @Test
        void putsEveryCardOfTheDeckAtAGivenPickedIndexWithEqualFrequency() {
            int[] counts = new int[DECK_SIZE];
            for (int round = 0; round < SAMPLE_SIZE * 2; round++) {
                counts[drawer.draw(ReversalMode.OFF, List.of(13), List.of(CardPosition.POSITION_1))
                        .get(0)
                        .cardId()]++;
            }

            double expected = (double) SAMPLE_SIZE * 2 / DECK_SIZE;
            double chiSquare = IntStream.of(counts)
                    .mapToDouble(observed -> Math.pow(observed - expected, 2) / expected)
                    .sum();
            assertThat(IntStream.of(counts).allMatch(count -> count > 0)).isTrue();
            assertThat(chiSquare).isLessThan(CHI_SQUARE_CRITICAL_77_DF_AT_1E_7);
        }

        @Test
        void givesEveryCardAnEqualChanceAtEveryPickedIndex() {
            int[] firstCardCounts = new int[DECK_SIZE];
            int[] secondCounts = new int[DECK_SIZE];
            for (int round = 0; round < SAMPLE_SIZE * 2; round++) {
                List<SpreadCard> cards = drawer.draw(ReversalMode.OFF, List.of(0, 77, 40), THREE_POSITIONS);
                firstCardCounts[cards.get(0).cardId()]++;
                secondCounts[cards.get(1).cardId()]++;
            }

            double expected = (double) SAMPLE_SIZE * 2 / DECK_SIZE;
            for (int[] counts : List.of(firstCardCounts, secondCounts)) {
                double chiSquare = IntStream.of(counts)
                        .mapToDouble(observed -> Math.pow(observed - expected, 2) / expected)
                        .sum();
                assertThat(chiSquare).isLessThan(CHI_SQUARE_CRITICAL_77_DF_AT_1E_7);
            }
        }

        @Test
        void neverReversesWhenModeIsOff() {
            for (int round = 0; round < 2_000; round++) {
                assertThat(drawer.draw(ReversalMode.OFF, List.of(1, 2, 3), THREE_POSITIONS))
                        .noneMatch(SpreadCard::isReversed);
            }
        }

        @Test
        void reversesAboutHalfOfTheCardsWhenModeIsBlocked() {
            int reversed = 0;
            int total = 0;
            for (int round = 0; round < SAMPLE_SIZE / 3; round++) {
                for (SpreadCard card : drawer.draw(ReversalMode.BLOCKED, List.of(1, 2, 3), THREE_POSITIONS)) {
                    total++;
                    if (card.isReversed()) {
                        reversed++;
                    }
                }
            }

            double ratio = (double) reversed / total;
            assertThat(ratio).isBetween(EXPECTED_REVERSED_RATIO - TOLERANCE, EXPECTED_REVERSED_RATIO + TOLERANCE);
        }

        @Test
        void decidesTheOrientationOfEachCardIndependentlyOfTheOthers() {
            Set<Integer> patterns = new HashSet<>();
            for (int round = 0; round < 2_000; round++) {
                int pattern = 0;
                for (SpreadCard card : drawer.draw(ReversalMode.BLOCKED, List.of(1, 2, 3), THREE_POSITIONS)) {
                    pattern = pattern * 2 + (card.isReversed() ? 1 : 0);
                }
                patterns.add(pattern);
            }

            assertThat(patterns).hasSize(8);
        }
    }

    @Nested
    class WithAControlledRandomSource {

        private final SecureRandom random = mock(SecureRandom.class);
        private final SpreadDrawer drawer = new SpreadDrawer(random);

        @Test
        void takesTheCardAtThePickedIndexOfTheShuffledDeckNotOfTheSortedDeck() {
            List<SpreadCard> cards = drawer.draw(ReversalMode.OFF, List.of(0, 1, 77), THREE_POSITIONS);

            List<Integer> shuffled = new ArrayList<>(IntStream.range(0, DECK_SIZE).boxed().toList());
            for (int index = DECK_SIZE - 1; index > 0; index--) {
                Collections.swap(shuffled, index, 0);
            }
            assertThat(cards)
                    .extracting(SpreadCard::cardId)
                    .containsExactly(shuffled.get(0), shuffled.get(1), shuffled.get(77));
            assertThat(cards).extracting(SpreadCard::cardId).isNotEqualTo(List.of(0, 1, 77));
            assertThat(cards).extracting(SpreadCard::pickedIndex).containsExactly(0, 1, 77);
        }

        @Test
        void assignsPositionsInSpreadOrder() {
            List<SpreadCard> cards = drawer.draw(ReversalMode.OFF, List.of(4, 5, 6), THREE_POSITIONS);

            assertThat(cards).extracting(SpreadCard::positionIndex).containsExactly(0, 1, 2);
            assertThat(cards)
                    .extracting(SpreadCard::position)
                    .containsExactly(CardPosition.PAST, CardPosition.PRESENT, CardPosition.FUTURE);
        }

        @Test
        void usesOneCoinPerCardWhenModeIsBlocked() {
            when(random.nextBoolean()).thenReturn(true, false, true);

            List<SpreadCard> cards = drawer.draw(ReversalMode.BLOCKED, List.of(4, 5, 6), THREE_POSITIONS);

            assertThat(cards).extracting(SpreadCard::isReversed).containsExactly(true, false, true);
        }

        @Test
        void doesNotConsumeTheReversalCoinWhenModeIsOff() {
            drawer.draw(ReversalMode.OFF, List.of(4, 5, 6), THREE_POSITIONS);

            verify(random, never()).nextBoolean();
        }

        @Test
        void refusesWithoutShufflingWhenModeIsOpposite() {
            assertThatThrownBy(() -> drawer.draw(ReversalMode.OPPOSITE, List.of(4, 5, 6), THREE_POSITIONS))
                    .isInstanceOfSatisfying(ApiException.class, ex -> assertThat(ex.getErrorCode().code())
                            .isEqualTo("error.spread.reversal_mode_unsupported"));
            verifyNoInteractions(random);
        }
    }
}
