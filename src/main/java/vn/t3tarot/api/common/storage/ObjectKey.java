package vn.t3tarot.api.common.storage;

import java.util.regex.Pattern;

public record ObjectKey(String value) {

    public static final int MAX_LENGTH = 255;

    private static final Pattern ALLOWED = Pattern.compile("[a-z0-9_.-]+(?:/[a-z0-9_.-]+)*");
    private static final String PARENT_MARKER = "..";
    private static final String CURRENT_SEGMENT = ".";

    public ObjectKey {
        if (value == null || value.isEmpty() || value.length() > MAX_LENGTH) {
            throw new IllegalArgumentException("object key length must be between 1 and " + MAX_LENGTH);
        }
        if (!ALLOWED.matcher(value).matches()
                || value.contains(PARENT_MARKER)
                || hasCurrentSegment(value)) {
            throw new IllegalArgumentException("object key contains a disallowed character or path pattern");
        }
    }

    public static ObjectKey of(String value) {
        return new ObjectKey(value);
    }

    private static boolean hasCurrentSegment(String value) {
        for (String segment : value.split("/")) {
            if (CURRENT_SEGMENT.equals(segment)) {
                return true;
            }
        }
        return false;
    }

    @Override
    public String toString() {
        return "ObjectKey[length=" + value.length() + "]";
    }
}
