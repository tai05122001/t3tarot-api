package vn.t3tarot.api.content.kbadmin.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import vn.t3tarot.api.content.CardOrientation;
import vn.t3tarot.api.content.MeaningTopic;
import vn.t3tarot.api.content.kbadmin.entity.MeaningFilter;

@Schema(description = "Selects every meaning of the version that matches all given fields; an empty object selects"
        + " every meaning in the required status")
public record MeaningFilterRequest(
        @Schema(description = "Topic of the meaning", example = "GENERAL", nullable = true) MeaningTopic topic,
        @Schema(description = "Orientation of the card", example = "UPRIGHT", nullable = true)
                CardOrientation orientation,
        @Schema(description = "Card id 0..77", example = "22", nullable = true) @Min(0) @Max(77) Integer cardId) {

    public MeaningFilter toFilter() {
        return new MeaningFilter(null, topic, orientation, cardId);
    }
}
