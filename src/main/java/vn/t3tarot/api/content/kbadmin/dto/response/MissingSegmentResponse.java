package vn.t3tarot.api.content.kbadmin.dto.response;

import io.swagger.v3.oas.annotations.media.Schema;
import vn.t3tarot.api.content.CardOrientation;
import vn.t3tarot.api.content.MeaningTopic;
import vn.t3tarot.api.content.kbadmin.entity.MissingSegment;
import vn.t3tarot.api.content.kbadmin.enumeration.MeaningStatus;

@Schema(description = "A (card, orientation, topic) segment that is not yet a valid PUBLISHED meaning")
public record MissingSegmentResponse(
        @Schema(description = "Card id 0..77", example = "22") int cardId,
        @Schema(description = "Orientation", example = "UPRIGHT") CardOrientation orientation,
        @Schema(description = "Topic", example = "GENERAL") MeaningTopic topic,
        @Schema(description = "Current status of the meaning; null when no meaning exists", nullable = true)
                MeaningStatus status) {

    public static MissingSegmentResponse from(MissingSegment segment) {
        return new MissingSegmentResponse(
                segment.cardId(), segment.orientation(), segment.topic(), segment.status());
    }
}
