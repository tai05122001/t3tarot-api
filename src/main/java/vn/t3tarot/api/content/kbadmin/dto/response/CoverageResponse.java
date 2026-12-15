package vn.t3tarot.api.content.kbadmin.dto.response;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;
import vn.t3tarot.api.content.MeaningTopic;
import vn.t3tarot.api.content.kbadmin.enumeration.ContentVersionStatus;

@Schema(description = "Coverage of a content version against the required topics")
public record CoverageResponse(
        @Schema(description = "Content version id", example = "1") int versionId,
        @Schema(description = "Label of the version", example = "kb-draft") String label,
        @Schema(description = "DRAFT, ACTIVE or RETIRED", example = "DRAFT") ContentVersionStatus status,
        @Schema(description = "Topics that must be complete before activation") List<MeaningTopic> requiredTopics,
        @Schema(description = "Segments needed: cards x 2 orientations x required topics", example = "156")
                int requiredSegmentCount,
        @Schema(description = "Required segments that already are valid PUBLISHED meanings", example = "0")
                int publishedSegmentCount,
        @Schema(
                        description = "True when every required segment is PUBLISHED, so the version can be"
                                + " activated",
                        example = "false")
                boolean isComplete,
        @Schema(description = "Number of DRAFT meanings in the whole version", example = "156") int draftCount,
        @Schema(description = "Number of REVIEWED meanings in the whole version", example = "0") int reviewedCount,
        @Schema(description = "Number of PUBLISHED meanings in the whole version", example = "0") int publishedCount,
        @Schema(description = "Required segments that are missing or not yet PUBLISHED, ordered by card")
                List<MissingSegmentResponse> missing) {

    public CoverageResponse {
        requiredTopics = List.copyOf(requiredTopics);
        missing = List.copyOf(missing);
    }
}
