package vn.t3tarot.api.content.kbadmin.dto.response;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import vn.t3tarot.api.content.kbadmin.entity.ContentVersionSummary;
import vn.t3tarot.api.content.kbadmin.enumeration.ContentVersionStatus;

@Schema(description = "A Card KB content version with its meaning counts by status")
public record ContentVersionResponse(
        @Schema(description = "Content version id", example = "1") int id,
        @Schema(description = "Unique label of the version", example = "kb-draft") String label,
        @Schema(description = "DRAFT, ACTIVE or RETIRED", example = "DRAFT") ContentVersionStatus status,
        @Schema(description = "When the version was activated; null if it never was", nullable = true)
                Instant activatedAt,
        @Schema(description = "When the version was created") Instant createdAt,
        @Schema(description = "Number of DRAFT meanings", example = "156") int draftCount,
        @Schema(description = "Number of REVIEWED meanings", example = "0") int reviewedCount,
        @Schema(description = "Number of PUBLISHED meanings", example = "0") int publishedCount) {

    public static ContentVersionResponse from(ContentVersionSummary summary) {
        return new ContentVersionResponse(
                summary.id(),
                summary.label(),
                summary.status(),
                summary.activatedAt(),
                summary.createdAt(),
                summary.draftCount(),
                summary.reviewedCount(),
                summary.publishedCount());
    }
}
