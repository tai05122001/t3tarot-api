package vn.t3tarot.api.identity.profile.dto.response;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;

@Schema(description = "Avatar codes the caller can pick from and the one currently selected")
public record AvatarListResponse(
        @Schema(
                        description = "Every avatar code the server accepts for avatarCode, in the fixed order of the"
                                + " server configuration. The client builds the image from the code; no URL is returned",
                        example = "[\"AVATAR_01\", \"AVATAR_02\", \"AVATAR_03\"]")
                List<String> avatarCodes,
        @Schema(
                        description = "Avatar code currently stored for the caller; null when none is selected. It can"
                                + " be absent from avatarCodes if the server list changed after the pick",
                        nullable = true,
                        example = "AVATAR_03")
                String selectedCode) {
}
