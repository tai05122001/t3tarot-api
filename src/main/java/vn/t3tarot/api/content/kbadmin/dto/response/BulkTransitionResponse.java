package vn.t3tarot.api.content.kbadmin.dto.response;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;

@Schema(description = "Outcome of a bulk approve or publish call; one failing meaning never blocks the others")
public record BulkTransitionResponse(
        @Schema(description = "Number of meanings changed by this call", example = "47") int updatedCount,
        @Schema(description = "Ids of the meanings changed by this call") List<Long> updatedIds,
        @Schema(description = "Meanings left untouched, each with the reason") List<SkippedMeaningResponse> skipped,
        @Schema(
                        description = "Filter mode only: true when more matching meanings remain, so the call can be"
                                + " repeated; always false in id mode",
                        example = "true")
                boolean hasMore) {

    public BulkTransitionResponse {
        updatedIds = List.copyOf(updatedIds);
        skipped = List.copyOf(skipped);
    }
}
