package vn.t3tarot.api.reading.spread.entity;

import java.time.Instant;
import java.util.UUID;
import vn.t3tarot.api.content.MeaningTopic;
import vn.t3tarot.api.reading.history.enumeration.SpreadType;
import vn.t3tarot.api.reading.history.enumeration.TimeFrame;
import vn.t3tarot.api.reading.shared.enumeration.ReversalMode;

public record NewSpreadReading(
        UUID id,
        UUID userId,
        SpreadType spreadType,
        MeaningTopic topic,
        TimeFrame timeFrame,
        ReversalMode reversalMode,
        String deckId,
        int contentVersionId,
        UUID idempotencyKey,
        Instant drawnAt,
        Instant questionExpiresAt,
        long creditCost,
        String priceVersion,
        int questionLimit) {
}
