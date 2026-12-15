package vn.t3tarot.api.reading.dailycard.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.security.SecureRandom;
import java.util.HashSet;
import java.util.Set;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import vn.t3tarot.api.common.error.ApiException;
import vn.t3tarot.api.reading.dailycard.entity.DrawnCard;
import vn.t3tarot.api.reading.dailycard.policy.DailyCardPolicy;
import vn.t3tarot.api.reading.shared.enumeration.ReversalMode;

class CardDrawerTest {

    private static final int SAMPLE_SIZE = 20_000;
    private static final double EXPECTED_REVERSED_RATIO = 0.5;
    private static final double TOLERANCE = 0.03;

    @Nested
    class WithTheRealRandomSource {

        private final CardDrawer drawer = new CardDrawer(new SecureRandom());

        @Test
        void neverReversesWhenModeIsOff() {
            for (int index = 0; index < SAMPLE_SIZE; index++) {
                assertThat(drawer.draw(ReversalMode.OFF).isReversed()).isFalse();
            }
        }

        @Test
        void reversesAboutHalfOfTheCardsWhenModeIsBlocked() {
            int reversed = 0;
            for (int index = 0; index < SAMPLE_SIZE; index++) {
                if (drawer.draw(ReversalMode.BLOCKED).isReversed()) {
                    reversed++;
                }
            }

            double ratio = (double) reversed / SAMPLE_SIZE;
            assertThat(ratio).isBetween(EXPECTED_REVERSED_RATIO - TOLERANCE, EXPECTED_REVERSED_RATIO + TOLERANCE);
        }

        @Test
        void drawsEveryCardIdAndNothingOutsideTheDeck() {
            Set<Integer> seen = new HashSet<>();
            for (int index = 0; index < SAMPLE_SIZE; index++) {
                seen.add(drawer.draw(ReversalMode.OFF).cardId());
            }

            assertThat(seen).hasSize(DailyCardPolicy.CARD_COUNT).allMatch(id -> id >= 0 && id <= 77);
        }
    }

    @Nested
    class WithAControlledRandomSource {

        private final SecureRandom random = mock(SecureRandom.class);
        private final CardDrawer drawer = new CardDrawer(random);

        @Test
        void mapsTheRandomValuesToTheDrawnCardWhenModeIsBlocked() {
            when(random.nextInt(DailyCardPolicy.CARD_COUNT)).thenReturn(77);
            when(random.nextBoolean()).thenReturn(true);

            assertThat(drawer.draw(ReversalMode.BLOCKED)).isEqualTo(new DrawnCard(77, true));
        }

        @Test
        void doesNotConsumeTheReversalCoinWhenModeIsOff() {
            when(random.nextInt(DailyCardPolicy.CARD_COUNT)).thenReturn(0);

            assertThat(drawer.draw(ReversalMode.OFF)).isEqualTo(new DrawnCard(0, false));
            verify(random, never()).nextBoolean();
        }

        @Test
        void refusesWithoutDrawingWhenModeIsOpposite() {
            assertThatThrownBy(() -> drawer.draw(ReversalMode.OPPOSITE))
                    .isInstanceOfSatisfying(ApiException.class, ex -> assertThat(ex.getErrorCode().code())
                            .isEqualTo("error.daily_card.reversal_mode_unsupported"));
            verifyNoInteractions(random);
        }
    }
}
