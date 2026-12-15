package vn.t3tarot.api.reading.spread.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.List;
import vn.t3tarot.api.content.MeaningTopic;
import vn.t3tarot.api.reading.history.enumeration.SpreadType;
import vn.t3tarot.api.reading.history.enumeration.TimeFrame;
import vn.t3tarot.api.reading.spread.policy.SpreadPolicy;

@Schema(description = "Create a spread reading in one step; the server shuffles, draws, stores and charges tokens")
public record CreateSpreadReadingRequest(
        @Schema(
                        description = "Spread type; decides the number of cards and the price",
                        requiredMode = Schema.RequiredMode.REQUIRED,
                        example = "THREE_CARD")
                @NotNull
                SpreadType spreadType,
        @Schema(
                        description = "Topic of the question",
                        requiredMode = Schema.RequiredMode.REQUIRED,
                        example = "LOVE")
                @NotNull
                MeaningTopic topic,
        @Schema(
                        description = "Time frame the question aims at",
                        requiredMode = Schema.RequiredMode.REQUIRED,
                        example = "ONE_MONTH")
                @NotNull
                TimeFrame horizon,
        @Schema(
                        description = "The question of the user; stored as data only. Not blank, at most 500 characters",
                        requiredMode = Schema.RequiredMode.REQUIRED,
                        maxLength = SpreadPolicy.QUESTION_MAX_LENGTH,
                        example = "Placeholder question")
                @NotBlank
                @Size(max = SpreadPolicy.QUESTION_MAX_LENGTH)
                @Pattern(regexp = "[^\u0000]*")
                String question,
        @Schema(
                        description = "How many questions the user pays for up front (the first one belongs to the"
                                + " reading); the allowed range is set by the server",
                        requiredMode = Schema.RequiredMode.REQUIRED,
                        example = "1")
                @NotNull
                Integer questionLimit,
        @Schema(
                        description = "Positions of the face-down cards the user picked, in spread order: distinct"
                                + " integers from 0 to 77, as many as the spread has cards",
                        requiredMode = Schema.RequiredMode.REQUIRED,
                        example = "[4, 17, 60]")
                @NotNull
                @Size(min = 1, max = SpreadPolicy.MAX_CARDS)
                List<@NotNull @Min(0) @Max(SpreadPolicy.MAX_PICKED_INDEX) Integer> picked) {

    @Override
    public String toString() {
        return "CreateSpreadReadingRequest[spreadType=" + spreadType + ", topic=" + topic + ", horizon=" + horizon
                + ", questionLimit=" + questionLimit + "]";
    }
}
