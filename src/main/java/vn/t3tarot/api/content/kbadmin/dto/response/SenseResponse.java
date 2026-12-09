package vn.t3tarot.api.content.kbadmin.dto.response;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "One sense (reading angle) of a meaning")
public record SenseResponse(
        @Schema(description = "Sense type such as CORE, BLOCKED, OPPOSITE", example = "CORE") String type,
        @Schema(description = "Text of the sense") String meaning) {
}
