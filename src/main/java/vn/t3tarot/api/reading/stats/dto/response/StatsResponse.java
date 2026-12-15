package vn.t3tarot.api.reading.stats.dto.response;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;

@Schema(description = "Reading statistics of the caller")
public record StatsResponse(
        @Schema(
                        description = "Number of readings of the caller in any status, daily card and spread alike",
                        example = "12")
                long readingCount,
        @Schema(
                        description = "Consecutive days with a daily card ending today (Asia/Ho_Chi_Minh), or ending"
                                + " yesterday while today's card is not drawn yet; 0 when neither day has one",
                        example = "4")
                int streakDays,
        @Schema(description = "Follow-up questions used over all readings", example = "0") long followupCount,
        @Schema(
                        description = "Whole days from the registration date to today (Asia/Ho_Chi_Minh); 0 on the"
                                + " registration day",
                        example = "30")
                long memberDays,
        @Schema(
                        description = "Topics of the spread readings (daily cards excluded): up to 3 most used, by"
                                + " count descending then topic ascending, then OTHER for the rest; empty without a"
                                + " spread")
                List<TopicShareResponse> topics,
        @Schema(
                        description = "Up to 3 most drawn cards over all readings, by count descending then card id"
                                + " ascending; empty without data")
                List<TopCardResponse> topCards) {

    public StatsResponse {
        topics = List.copyOf(topics);
        topCards = List.copyOf(topCards);
    }
}
