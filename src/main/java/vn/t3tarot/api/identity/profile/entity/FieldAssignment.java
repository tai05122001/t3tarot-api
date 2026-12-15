package vn.t3tarot.api.identity.profile.entity;

public record FieldAssignment<T>(boolean provided, T value) {

    public FieldAssignment {
        if (!provided && value != null) {
            throw new IllegalArgumentException("An unchanged field cannot carry a value");
        }
    }

    public static <T> FieldAssignment<T> unchanged() {
        return new FieldAssignment<>(false, null);
    }

    public static <T> FieldAssignment<T> clear() {
        return new FieldAssignment<>(true, null);
    }

    public static <T> FieldAssignment<T> set(T value) {
        return new FieldAssignment<>(true, value);
    }

    @Override
    public String toString() {
        return "FieldAssignment[provided=" + provided + "]";
    }
}
