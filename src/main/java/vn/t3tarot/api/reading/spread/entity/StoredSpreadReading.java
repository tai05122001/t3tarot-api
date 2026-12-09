package vn.t3tarot.api.reading.spread.entity;

import java.util.List;
import java.util.UUID;
import vn.t3tarot.api.content.MeaningTopic;
import vn.t3tarot.api.reading.history.enumeration.ReadingKind;
import vn.t3tarot.api.reading.history.enumeration.SpreadType;
import vn.t3tarot.api.reading.history.enumeration.TimeFrame;
import vn.t3tarot.api.reading.shared.enumeration.ReadingStatus;

public record StoredSpreadReading(
        UUID readingId,
        ReadingKind kind,
        SpreadType spreadType,
        MeaningTopic topic,
        TimeFrame timeFrame,
        ReadingStatus status,
        int questionLimit,
        long creditCost,
        String priceVersion,
        List<StoredSpreadCard> cards) {

    public StoredSpreadReading {
        cards = List.copyOf(cards);
    }

    public boolean matches(
            SpreadType requestedSpreadType,
            MeaningTopic requestedTopic,
            TimeFrame requestedTimeFrame,
            int requestedQuestionLimit,
            List<Integer> requestedPicked) {
        return kind == ReadingKind.SPREAD
                && spreadType == requestedSpreadType
                && topic == requestedTopic
                && timeFrame == requestedTimeFrame
                && questionLimit == requestedQuestionLimit
                && cards.stream().map(StoredSpreadCard::pickedIndex).toList().equals(requestedPicked);
    }
}
