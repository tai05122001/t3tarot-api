package vn.t3tarot.api.reading.stats.dto.response;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Share of one topic among the spread readings of the caller")
public record TopicShareResponse(
        @Schema(
                        description = "A topic name (LOVE, CAREER, FINANCE, FAMILY_RELATIONSHIPS, SELF, GENERAL) or"
                                + " OTHER for all remaining topics merged",
                        example = "LOVE")
                String topic,
        @Schema(
                        description = "Whole percent; the percents of all items add up to exactly 100",
                        minimum = "0",
                        maximum = "100",
                        example = "50")
                int percent) {
}
