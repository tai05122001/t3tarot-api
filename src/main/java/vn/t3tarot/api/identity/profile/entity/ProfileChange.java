package vn.t3tarot.api.identity.profile.entity;

import java.time.LocalDate;
import vn.t3tarot.api.identity.profile.enumeration.ReversalMode;

public record ProfileChange(
        String displayName,
        ReversalMode reversalMode,
        FieldAssignment<String> phone,
        FieldAssignment<String> avatarCode,
        FieldAssignment<LocalDate> birthDate) {

    @Override
    public String toString() {
        return "ProfileChange[reversalMode=" + reversalMode + "]";
    }
}
