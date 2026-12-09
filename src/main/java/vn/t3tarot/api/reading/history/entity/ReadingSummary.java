package vn.t3tarot.api.reading.history.entity;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;
import vn.t3tarot.api.content.MeaningTopic;
import vn.t3tarot.api.reading.history.enumeration.ReadingKind;
import vn.t3tarot.api.reading.history.enumeration.SpreadType;
import vn.t3tarot.api.reading.history.enumeration.TimeFrame;
import vn.t3tarot.api.reading.shared.enumeration.ReadingStatus;

public record ReadingSummary(
        UUID readingId,
        ReadingKind kind,
        SpreadType spreadType,
        MeaningTopic topic,
        TimeFrame timeFrame,
        LocalDate drawDate,
        ReadingStatus status,
        Instant createdAt,
        boolean isContentPurged) {
}
