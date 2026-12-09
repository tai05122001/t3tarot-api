package vn.t3tarot.api.reading.spread.entity;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import vn.t3tarot.api.content.MeaningTopic;
import vn.t3tarot.api.reading.history.enumeration.CardPosition;
import vn.t3tarot.api.reading.history.enumeration.ReadingKind;
import vn.t3tarot.api.reading.history.enumeration.SpreadType;
import vn.t3tarot.api.reading.history.enumeration.TimeFrame;
import vn.t3tarot.api.reading.shared.enumeration.ReadingStatus;

class StoredSpreadReadingTest {

    private static final List<Integer> PICKED = List.of(4, 17, 60);

    private static StoredSpreadReading spread(ReadingKind kind, TimeFrame timeFrame, List<Integer> pickedIndexes) {
        List<StoredSpreadCard> cards = new ArrayList<>();
        List<CardPosition> positions = List.of(CardPosition.PAST, CardPosition.PRESENT, CardPosition.FUTURE);
        for (int index = 0; index < pickedIndexes.size(); index++) {
            cards.add(new StoredSpreadCard(index, positions.get(index), index + 10, false, pickedIndexes.get(index)));
        }
        return new StoredSpreadReading(
                UUID.randomUUID(),
                kind,
                SpreadType.THREE_CARD,
                MeaningTopic.LOVE,
                timeFrame,
                ReadingStatus.DRAWN,
                2,
                20,
                "2026-12-v1",
                cards);
    }

    @Test
    void matchesTheRequestItWasCreatedFrom() {
        StoredSpreadReading stored = spread(ReadingKind.SPREAD, TimeFrame.ONE_MONTH, PICKED);

        assertThat(stored.matches(SpreadType.THREE_CARD, MeaningTopic.LOVE, TimeFrame.ONE_MONTH, 2, PICKED)).isTrue();
    }

    @Test
    void doesNotMatchWhenAnyFieldDiffers() {
        StoredSpreadReading stored = spread(ReadingKind.SPREAD, TimeFrame.ONE_MONTH, PICKED);

        assertThat(stored.matches(SpreadType.FIVE_CARD, MeaningTopic.LOVE, TimeFrame.ONE_MONTH, 2, PICKED)).isFalse();
        assertThat(stored.matches(SpreadType.THREE_CARD, MeaningTopic.SELF, TimeFrame.ONE_MONTH, 2, PICKED)).isFalse();
        assertThat(stored.matches(SpreadType.THREE_CARD, MeaningTopic.LOVE, TimeFrame.ONE_WEEK, 2, PICKED)).isFalse();
        assertThat(stored.matches(SpreadType.THREE_CARD, MeaningTopic.LOVE, TimeFrame.ONE_MONTH, 3, PICKED)).isFalse();
        assertThat(stored.matches(SpreadType.THREE_CARD, MeaningTopic.LOVE, TimeFrame.ONE_MONTH, 2, List.of(4, 60, 17)))
                .isFalse();
        assertThat(stored.matches(SpreadType.THREE_CARD, MeaningTopic.LOVE, TimeFrame.ONE_MONTH, 2, List.of(4, 17)))
                .isFalse();
    }

    @Test
    void neverMatchesADailyReading() {
        StoredSpreadReading daily = spread(ReadingKind.DAILY, TimeFrame.ONE_MONTH, PICKED);

        assertThat(daily.matches(SpreadType.THREE_CARD, MeaningTopic.LOVE, TimeFrame.ONE_MONTH, 2, PICKED)).isFalse();
    }

    @Test
    void neverMatchesAReadingWhoseCardsHaveNoPickedIndex() {
        List<StoredSpreadCard> cards = List.of(
                new StoredSpreadCard(0, CardPosition.PAST, 1, false, null),
                new StoredSpreadCard(1, CardPosition.PRESENT, 2, false, null),
                new StoredSpreadCard(2, CardPosition.FUTURE, 3, false, null));
        StoredSpreadReading legacy = new StoredSpreadReading(
                UUID.randomUUID(), ReadingKind.SPREAD, SpreadType.THREE_CARD, MeaningTopic.LOVE, TimeFrame.ONE_MONTH,
                ReadingStatus.DRAWN, 2, 20, "2026-12-v1", cards);

        assertThat(legacy.matches(SpreadType.THREE_CARD, MeaningTopic.LOVE, TimeFrame.ONE_MONTH, 2, PICKED)).isFalse();
    }

    @Test
    void copiesTheCardListDefensively() {
        List<StoredSpreadCard> cards = new ArrayList<>();
        cards.add(new StoredSpreadCard(0, CardPosition.PAST, 1, false, 4));
        StoredSpreadReading stored = new StoredSpreadReading(
                UUID.randomUUID(), ReadingKind.SPREAD, SpreadType.ONE_CARD, MeaningTopic.GENERAL, TimeFrame.ONE_WEEK,
                ReadingStatus.DRAWN, 1, 10, "2026-12-v1", cards);

        cards.clear();

        assertThat(stored.cards()).hasSize(1);
    }
}
