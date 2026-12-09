package vn.t3tarot.api.reading.dailycard.entity;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;
import vn.t3tarot.api.reading.shared.enumeration.ReversalMode;

public record NewDailyReading(
        UUID id,
        UUID userId,
        LocalDate drawDate,
        ReversalMode reversalMode,
        String deckId,
        int contentVersionId,
        UUID idempotencyKey,
        Instant drawnAt,
        Instant questionExpiresAt) {
}
