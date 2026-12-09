package vn.t3tarot.api.content.kbimport.enumeration;

import java.util.Optional;

public enum SenseType {
    CORE,
    OPPOSITE,
    BLOCKED,
    INTERNAL,
    EXCESS,
    SHADOW,
    DEEPER,
    CLASSICAL_WAITE,
    OTHER;

    public static Optional<SenseType> parse(String value) {
        if (value == null) {
            return Optional.empty();
        }
        for (SenseType type : values()) {
            if (type.name().equals(value)) {
                return Optional.of(type);
            }
        }
        return Optional.empty();
    }
}
