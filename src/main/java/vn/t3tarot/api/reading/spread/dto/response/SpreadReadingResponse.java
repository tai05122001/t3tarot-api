package vn.t3tarot.api.reading.spread.dto.response;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;
import java.util.UUID;
import vn.t3tarot.api.content.MeaningTopic;
import vn.t3tarot.api.reading.history.dto.response.ReadingCardResponse;
import vn.t3tarot.api.reading.history.enumeration.SpreadType;
import vn.t3tarot.api.reading.history.enumeration.TimeFrame;
import vn.t3tarot.api.reading.shared.enumeration.ReadingStatus;

@Schema(description = "A spread reading that was drawn and paid for")
public record SpreadReadingResponse(
        @Schema(description = "Reading id", format = "uuid", example = "0192f3a4-7b2c-7d10-9a3e-5c1d2e3f4a5b")
                UUID readingId,
        @Schema(description = "Reading status; a freshly created spread is DRAWN", example = "DRAWN")
                ReadingStatus status,
        @Schema(description = "Spread type", example = "THREE_CARD") SpreadType spreadType,
        @Schema(description = "Topic of the reading", example = "LOVE") MeaningTopic topic,
        @Schema(description = "Time frame of the reading", example = "ONE_MONTH") TimeFrame horizon,
        @Schema(description = "Number of questions paid for, the first one included", example = "1")
                int questionLimit,
        @Schema(description = "Tokens charged for this reading (long)", example = "15") long creditCost,
        @Schema(
                        description = "Token balance after the charge (long); on a replay of the same Idempotency-Key"
                                + " it is the current balance",
                        example = "35")
                long balance,
        @Schema(description = "Drawn cards ordered by position in the spread; the deck order is never returned")
                List<ReadingCardResponse> cards) {

    public SpreadReadingResponse {
        cards = List.copyOf(cards);
    }
}
