package vn.t3tarot.api.content.kbadmin.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Size;
import vn.t3tarot.api.content.kbadmin.policy.KbAdminPolicy;

@Schema(description = "Optional body of the approve call; every field may be omitted")
public record ApproveMeaningRequest(
        @Schema(
                        description = "Reviewer note; required when the card is in the sensitive list",
                        maxLength = KbAdminPolicy.REVIEW_NOTE_MAX_LENGTH,
                        nullable = true)
                @Size(max = KbAdminPolicy.REVIEW_NOTE_MAX_LENGTH)
                String reviewNote,
        @Schema(
                        description = "True moves the meaning straight to PUBLISHED; false or omitted moves it to"
                                + " REVIEWED and a separate publish call is needed",
                        defaultValue = "false")
                boolean publish) {

    public static ApproveMeaningRequest empty() {
        return new ApproveMeaningRequest(null, false);
    }
}
