package vn.t3tarot.api.content.kbadmin.entity;

import java.time.Instant;
import vn.t3tarot.api.content.CardOrientation;
import vn.t3tarot.api.content.MeaningTopic;
import vn.t3tarot.api.content.kbadmin.enumeration.MeaningStatus;

public record MeaningSummary(
        long id,
        int cardId,
        String cardCode,
        CardOrientation orientation,
        MeaningTopic topic,
        MeaningStatus status,
        String draftedBy,
        String reviewedBy,
        Instant reviewedAt,
        Instant publishedAt,
        Instant updatedAt) {
}
