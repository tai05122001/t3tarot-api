package vn.t3tarot.api.identity.profile.dto.response;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;
import vn.t3tarot.api.identity.profile.entity.Profile;
import vn.t3tarot.api.identity.profile.enumeration.ReversalMode;
import vn.t3tarot.api.identity.profile.enumeration.ZodiacSign;
import vn.t3tarot.api.identity.profile.policy.ZodiacPolicy;

@Schema(description = "Profile of the caller")
public record ProfileResponse(
        @Schema(description = "User id", format = "uuid", example = "3f2a9c1e-7b4d-4e8a-9c2f-1a2b3c4d5e6f")
                UUID userId,
        @Schema(
                        description = "Username of the password login; null when the account has no password login",
                        nullable = true,
                        example = "tarot_tester")
                String username,
        @Schema(description = "Display name; null when never set", nullable = true, example = "Placeholder name")
                String displayName,
        @Schema(
                        description = "Verified email in lower case (an EMAIL identity first, then GOOGLE); null when"
                                + " the account has no verified email",
                        nullable = true,
                        example = "someone@example.test")
                String email,
        @Schema(
                        description = "Reversal mode applied to the next readings",
                        allowableValues = {"OFF", "BLOCKED", "OPPOSITE"},
                        example = "BLOCKED")
                ReversalMode reversalMode,
        @Schema(
                        description = "Days a question and its interpretation are kept after a reading",
                        minimum = "7",
                        maximum = "30",
                        example = "7")
                int questionRetentionDays,
        @Schema(
                        description = "Number of readings of the caller in any status, daily card and spread alike",
                        example = "12")
                long readingCount,
        @Schema(description = "When the account was created", format = "date-time", example = "2026-11-21T05:00:00Z")
                Instant createdAt,
        @Schema(
                        description = "Contact phone number in E.164 as stored (not verified, not unique); null when"
                                + " never set or cleared",
                        nullable = true,
                        example = "+84900000000")
                String phone,
        @Schema(
                        description = "Code of the avatar picked from the predefined set; null when never set or"
                                + " cleared",
                        nullable = true,
                        example = "AVATAR_01")
                String avatarCode,
        @Schema(
                        description = "Date of birth in the Gregorian calendar, ISO-8601 yyyy-MM-dd; null when never"
                                + " set or cleared",
                        format = "date",
                        nullable = true,
                        example = "1995-08-15")
                LocalDate birthDate,
        @Schema(
                        description = "Western zodiac sign derived from birthDate with fixed Gregorian boundaries;"
                                + " null when birthDate is null. Read-only, it cannot be sent",
                        nullable = true,
                        allowableValues = {
                            "ARIES", "TAURUS", "GEMINI", "CANCER", "LEO", "VIRGO", "LIBRA", "SCORPIO", "SAGITTARIUS",
                            "CAPRICORN", "AQUARIUS", "PISCES"
                        },
                        example = "LEO")
                ZodiacSign zodiacSign) {

    public static ProfileResponse from(Profile profile, long readingCount) {
        return new ProfileResponse(
                profile.userId(),
                profile.username(),
                profile.displayName(),
                profile.email(),
                profile.reversalMode(),
                profile.questionRetentionDays(),
                readingCount,
                profile.createdAt(),
                profile.phone(),
                profile.avatarCode(),
                profile.birthDate(),
                profile.birthDate() == null ? null : ZodiacPolicy.signOf(profile.birthDate()));
    }

    @Override
    public String toString() {
        return "ProfileResponse[userId=" + userId + ", reversalMode=" + reversalMode + "]";
    }
}
