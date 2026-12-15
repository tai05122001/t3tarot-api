package vn.t3tarot.api.content.kbadmin.dto.response;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "A meaning left untouched by a bulk call and the reason as an error code")
public record SkippedMeaningResponse(
        @Schema(description = "Meaning id", example = "42") long meaningId,
        @Schema(
                        description = "error.resource.not_found, error.card_meaning.invalid_transition or"
                                + " error.card_meaning.requires_individual_review",
                        example = "error.card_meaning.invalid_transition")
                String code) {
}
