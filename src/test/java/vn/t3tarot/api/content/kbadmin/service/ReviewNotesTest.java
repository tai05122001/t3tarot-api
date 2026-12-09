package vn.t3tarot.api.content.kbadmin.service;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

class ReviewNotesTest {

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"", " ", "   \t\n"})
    void blankNoteBecomesNull(String note) {
        assertThat(ReviewNotes.normalize(note)).isNull();
    }

    @Test
    void stripsSurroundingWhitespaceOnly() {
        assertThat(ReviewNotes.normalize("  checked  by hand \n")).isEqualTo("checked  by hand");
    }
}
