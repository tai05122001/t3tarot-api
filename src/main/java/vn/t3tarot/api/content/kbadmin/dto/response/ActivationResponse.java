package vn.t3tarot.api.content.kbadmin.dto.response;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;

@Schema(description = "Result of activating a content version")
public record ActivationResponse(
        @Schema(description = "Id of the version that is now ACTIVE", example = "2") int versionId,
        @Schema(description = "Label of that version", example = "kb-draft") String label,
        @Schema(description = "When it was activated") Instant activatedAt,
        @Schema(description = "Id of the version retired by this call; null when none was ACTIVE", nullable = true)
                Integer previousActiveVersionId) {
}
