package vn.t3tarot.api.reading.history.dto.response;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import vn.t3tarot.api.content.MeaningTopic;
import vn.t3tarot.api.reading.history.entity.ReadingSummary;
import vn.t3tarot.api.reading.history.enumeration.ReadingKind;
import vn.t3tarot.api.reading.history.enumeration.SpreadType;
import vn.t3tarot.api.reading.history.enumeration.TimeFrame;
import vn.t3tarot.api.reading.shared.enumeration.ReadingStatus;

@Schema(description = "One reading in the history of the caller")
public record ReadingSummaryResponse(
        @Schema(description = "Reading id", format = "uuid", example = "0192f3a4-7b2c-7d10-9a3e-5c1d2e3f4a5b")
                UUID readingId,
        @Schema(description = "DAILY for the daily card, SPREAD for a three or five card spread", example = "DAILY")
                ReadingKind kind,
        @Schema(description = "Spread type", example = "ONE_CARD") SpreadType spreadType,
        @Schema(description = "Topic of the reading; the daily card always uses GENERAL", example = "GENERAL")
                MeaningTopic topic,
        @Schema(description = "Time frame chosen for a spread; null for the daily card", nullable = true)
                TimeFrame timeFrame,
        @Schema(
                        description = "Draw date in Asia/Ho_Chi_Minh; null for a spread",
                        format = "date",
                        example = "2026-11-21",
                        nullable = true)
                LocalDate drawDate,
        @Schema(description = "Reading status", example = "DRAWN") ReadingStatus status,
        @Schema(description = "When the reading was created", format = "date-time", example = "2026-11-21T05:00:00Z")
                Instant createdAt,
        @Schema(
                        description = "True when the question and interpretation were deleted or have passed their"
                                + " retention period; only topic, spread type, date and drawn cards remain",
                        example = "false")
                boolean isContentPurged,
        @Schema(description = "Drawn cards ordered by position in the spread; empty before the cards are drawn")
                List<ReadingCardResponse> cards) {

    public ReadingSummaryResponse {
        cards = List.copyOf(cards);
    }

    public static ReadingSummaryResponse from(ReadingSummary summary, List<ReadingCardResponse> cards) {
        return new ReadingSummaryResponse(
                summary.readingId(),
                summary.kind(),
                summary.spreadType(),
                summary.topic(),
                summary.timeFrame(),
                summary.drawDate(),
                summary.status(),
                summary.createdAt(),
                summary.isContentPurged(),
                cards);
    }
}
