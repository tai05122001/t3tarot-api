package vn.t3tarot.api.reading.history.dto.response;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;
import vn.t3tarot.api.reading.history.enumeration.CardPosition;
import vn.t3tarot.api.reading.history.enumeration.CardTextSource;

@Schema(description = "The question and the interpretation stored for a reading")
public record ReadingContentResponse(
        @Schema(description = "Question of the user; null when none was stored", nullable = true) String question,
        @Schema(description = "Interpretation of each card; empty until an interpretation exists")
                List<CardTextResponse> cardTexts,
        @Schema(description = "Overview of the whole reading; null until an interpretation exists", nullable = true)
                String overview,
        @Schema(description = "Pieces of advice; empty until an interpretation exists") List<String> advice) {

    public ReadingContentResponse {
        cardTexts = cardTexts == null ? List.of() : List.copyOf(cardTexts);
        advice = advice == null ? List.of() : List.copyOf(advice);
    }

    @Schema(description = "Interpretation of one card")
    public record CardTextResponse(
            @Schema(description = "Position of the card in the spread", example = "DAILY") CardPosition position,
            @Schema(description = "Interpretation text") String text,
            @Schema(description = "Where the text came from: LLM, or KB_FALLBACK when taken from the card knowledge base")
                    CardTextSource source) {
    }
}
