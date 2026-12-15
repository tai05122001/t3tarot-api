package vn.t3tarot.api.reading.dailycard.entity;

import java.time.LocalDate;
import java.util.UUID;
import vn.t3tarot.api.reading.shared.enumeration.ReadingStatus;

public record DailyReading(UUID readingId, LocalDate drawDate, ReadingStatus status, int cardId, boolean isReversed) {
}
