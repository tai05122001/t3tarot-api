package vn.t3tarot.api.reading.dailycard.dto.response;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.LocalDate;
import java.util.UUID;
import vn.t3tarot.api.reading.dailycard.entity.DailyReading;
import vn.t3tarot.api.reading.shared.enumeration.ReadingStatus;

@Schema(description = "The daily card of the caller for today in Vietnam time")
public record DailyCardResponse(
        @Schema(description = "Reading id", format = "uuid", example = "0192f3a4-7b2c-7d10-9a3e-5c1d2e3f4a5b")
                UUID readingId,
        @Schema(description = "Draw date in Asia/Ho_Chi_Minh", format = "date", example = "2026-11-21")
                LocalDate drawDate,
        @Schema(description = "Reading status; a freshly drawn daily card is DRAWN", example = "DRAWN")
                ReadingStatus status,
        @Schema(description = "The drawn card; the client shows it face down until the user flips it")
                CardResponse card) {

    @Schema(description = "A drawn card")
    public record CardResponse(
            @Schema(description = "Card id from 0 to 77", minimum = "0", maximum = "77", example = "16") int id,
            @Schema(description = "Stable card code", example = "THE_TOWER") String code,
            @Schema(description = "True when the card was drawn reversed", example = "false") boolean isReversed) {
    }

    public static DailyCardResponse from(DailyReading reading, String cardCode) {
        return new DailyCardResponse(
                reading.readingId(),
                reading.drawDate(),
                reading.status(),
                new CardResponse(reading.cardId(), cardCode, reading.isReversed()));
    }
}
