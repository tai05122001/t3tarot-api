package vn.t3tarot.api.identity.profile.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Pattern;
import org.hibernate.validator.constraints.CodePointLength;
import vn.t3tarot.api.identity.profile.enumeration.ReversalMode;
import vn.t3tarot.api.identity.profile.policy.ProfilePolicy;

@Schema(
        description = "Fields of the profile to change. Send any subset; a field that is absent or null is left"
                + " unchanged, and at least one field must carry a value. phone, avatarCode and birthDate can be"
                + " cleared by sending an empty string. Unknown fields are ignored")
public record UpdateProfileRequest(
        @Schema(
                        description = "New display name. Surrounding whitespace is trimmed first; the result must not"
                                + " be empty, has at most 40 Unicode code points (an emoji counts as one) and must"
                                + " not contain control characters or line breaks",
                        maxLength = ProfilePolicy.DISPLAY_NAME_MAX_LENGTH,
                        nullable = true,
                        example = "Placeholder name")
                @CodePointLength(min = 1, max = ProfilePolicy.DISPLAY_NAME_MAX_LENGTH)
                @Pattern(regexp = ProfilePolicy.DISPLAY_NAME_FORBIDDEN_CHARS_REGEX)
                String displayName,
        @Schema(
                        description = "New reversal mode, applied to readings drawn after the change only. Only OFF"
                                + " and BLOCKED can be selected; OPPOSITE is answered with 422",
                        nullable = true,
                        allowableValues = {"OFF", "BLOCKED", "OPPOSITE"},
                        example = "BLOCKED")
                ReversalMode reversalMode,
        @Schema(
                        description = "New contact phone number; empty string clears it. Spaces, dots, hyphens and"
                                + " parentheses are removed; a Vietnamese national number of 10 digits starting with 0"
                                + " becomes +84 followed by the last 9 digits; any other value must start with + and"
                                + " match E.164, that is ^\\+[1-9][0-9]{7,14}$ (8 to 15 digits). Stored as contact"
                                + " information only: not verified and not unique",
                        nullable = true,
                        example = "0900000000")
                String phone,
        @Schema(
                        description = "New avatar code; empty string clears it. Must be exactly one of the codes the"
                                + " server allows (case sensitive)",
                        nullable = true,
                        example = "AVATAR_01")
                String avatarCode,
        @Schema(
                        description = "New date of birth in the Gregorian calendar, ISO-8601 yyyy-MM-dd only; empty"
                                + " string clears it. Must be between 1900-01-01 and today in Asia/Ho_Chi_Minh. The"
                                + " zodiac sign in the response is derived from it",
                        nullable = true,
                        format = "date",
                        example = "1995-08-15")
                String birthDate) {

    public UpdateProfileRequest {
        displayName = displayName == null ? null : displayName.strip();
    }

    public boolean hasChanges() {
        return displayName != null || reversalMode != null || phone != null || avatarCode != null || birthDate != null;
    }

    @Override
    public String toString() {
        return "UpdateProfileRequest[reversalMode=" + reversalMode + "]";
    }
}
