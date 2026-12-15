package vn.t3tarot.api.identity.profile.entity;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;
import vn.t3tarot.api.identity.profile.enumeration.ReversalMode;

public record Profile(
        UUID userId,
        String username,
        String displayName,
        String email,
        ReversalMode reversalMode,
        int questionRetentionDays,
        Instant createdAt,
        String phone,
        String avatarCode,
        LocalDate birthDate) {

    @Override
    public String toString() {
        return "Profile[userId=" + userId + ", reversalMode=" + reversalMode + "]";
    }
}
