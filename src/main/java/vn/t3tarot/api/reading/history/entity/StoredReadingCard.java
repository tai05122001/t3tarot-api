package vn.t3tarot.api.reading.history.entity;

import java.util.UUID;
import vn.t3tarot.api.reading.history.enumeration.CardPosition;

public record StoredReadingCard(UUID readingId, CardPosition position, int cardId, boolean isReversed) {
}
