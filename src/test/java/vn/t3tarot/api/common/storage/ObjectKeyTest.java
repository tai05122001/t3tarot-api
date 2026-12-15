package vn.t3tarot.api.common.storage;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

class ObjectKeyTest {

    @ParameterizedTest
    @ValueSource(strings = {"a", "abc-123_x.png", "folder/sub-folder/file.v2.jpg", "0", "a.b"})
    void acceptsAllowedKeys(String value) {
        assertThat(ObjectKey.of(value).value()).isEqualTo(value);
    }

    @Test
    void acceptsKeyOfMaximumLength() {
        String value = "a".repeat(ObjectKey.MAX_LENGTH);

        assertThat(new ObjectKey(value).value()).hasSize(ObjectKey.MAX_LENGTH);
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {
        "/leading",
        "trailing/",
        "double//slash",
        "a/../b",
        "..",
        "a..b",
        "a/./b",
        ".",
        "Upper",
        "with space",
        "question?mark",
        "back\\slash",
        "tab\tchar",
        "new\nline",
        "tiếng-việt",
        "emoji-\uD83D\uDE00",
        "star*",
        "percent%20"
    })
    void rejectsDisallowedKeys(String value) {
        assertThatThrownBy(() -> ObjectKey.of(value)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void rejectsKeyLongerThanMaximum() {
        String value = "a".repeat(ObjectKey.MAX_LENGTH + 1);

        assertThatThrownBy(() -> ObjectKey.of(value)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void toStringDoesNotExposeKey() {
        ObjectKey key = ObjectKey.of("secret/path/file.png");

        assertThat(key.toString()).doesNotContain("secret").doesNotContain("file.png");
    }

    @Test
    void equalKeysAreEqual() {
        assertThat(ObjectKey.of("a/b")).isEqualTo(ObjectKey.of("a/b")).hasSameHashCodeAs(ObjectKey.of("a/b"));
    }
}
