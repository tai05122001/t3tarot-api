package vn.t3tarot.api.reading.stats.dto.response;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "A card the caller drew often")
public record TopCardResponse(
        @Schema(description = "Stable card code", example = "THE_FOOL") String cardCode,
        @Schema(description = "How many times the card was drawn, upright or reversed", example = "3") long count) {
}
