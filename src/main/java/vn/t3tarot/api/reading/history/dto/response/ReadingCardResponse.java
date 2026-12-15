package vn.t3tarot.api.reading.history.dto.response;

import io.swagger.v3.oas.annotations.media.Schema;
import vn.t3tarot.api.reading.history.enumeration.CardPosition;

@Schema(description = "A card drawn for a reading")
public record ReadingCardResponse(
        @Schema(description = "Position of the card in the spread", example = "DAILY") CardPosition position,
        @Schema(description = "Card id from 0 to 77", minimum = "0", maximum = "77", example = "16") int id,
        @Schema(description = "Stable card code", example = "THE_TOWER") String code,
        @Schema(description = "True when the card was drawn reversed", example = "false") boolean isReversed) {
}
