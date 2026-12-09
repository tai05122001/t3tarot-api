package vn.t3tarot.api.content.kbadmin.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;
import vn.t3tarot.api.content.kbadmin.entity.BulkSelection;
import vn.t3tarot.api.content.kbadmin.policy.KbAdminPolicy;

@Schema(description = "Approve many DRAFT meanings of one version. Give exactly one of meaningIds and filter")
public record BulkApproveMeaningsRequest(
        @Schema(description = "Explicit meaning ids; duplicates are processed once", nullable = true)
                @Size(max = KbAdminPolicy.BULK_IDS_HARD_LIMIT)
                List<@NotNull Long> meaningIds,
        @Schema(
                        description = "Select DRAFT meanings by filter, at most the configured bulk size per call",
                        nullable = true)
                @Valid
                MeaningFilterRequest filter,
        @Schema(description = "True moves the meanings straight to PUBLISHED", defaultValue = "false")
                boolean publish,
        @Schema(description = "Reviewer note stored on every approved meaning", nullable = true)
                @Size(max = KbAdminPolicy.REVIEW_NOTE_MAX_LENGTH)
                String reviewNote) {

    public BulkSelection toSelection() {
        return BulkSelection.of(meaningIds, filter == null ? null : filter.toFilter());
    }
}
