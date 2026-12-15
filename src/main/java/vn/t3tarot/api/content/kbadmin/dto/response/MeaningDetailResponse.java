package vn.t3tarot.api.content.kbadmin.dto.response;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.util.List;
import vn.t3tarot.api.content.CardOrientation;
import vn.t3tarot.api.content.MeaningTopic;
import vn.t3tarot.api.content.kbadmin.enumeration.MeaningStatus;

@Schema(description = "One Card KB meaning with its text, senses and review data")
public record MeaningDetailResponse(
        @Schema(description = "Meaning id", example = "42") long id,
        @Schema(description = "Card id 0..77", example = "22") int cardId,
        @Schema(description = "Card code", example = "ACE_OF_WANDS") String cardCode,
        @Schema(description = "Orientation", example = "UPRIGHT") CardOrientation orientation,
        @Schema(description = "Topic", example = "GENERAL") MeaningTopic topic,
        @Schema(description = "DRAFT, REVIEWED or PUBLISHED", example = "DRAFT") MeaningStatus status,
        @Schema(description = "Who drafted the meaning", example = "ai-draft") String draftedBy,
        @Schema(description = "User id of the reviewer; null until reviewed", nullable = true) String reviewedBy,
        @Schema(description = "When the meaning was reviewed", nullable = true) Instant reviewedAt,
        @Schema(description = "When the meaning was published", nullable = true) Instant publishedAt,
        @Schema(description = "When the meaning last changed") Instant updatedAt,
        @Schema(description = "Keywords of the meaning") List<String> keywords,
        @Schema(description = "Body text of the meaning") String body,
        @Schema(description = "Senses in display order") List<SenseResponse> senses,
        @Schema(description = "Reviewer note", nullable = true) String reviewNote) {

    public MeaningDetailResponse {
        keywords = List.copyOf(keywords);
        senses = List.copyOf(senses);
    }
}
