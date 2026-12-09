package vn.t3tarot.api.content.kbimport.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;

class KbImportExceptionTest {

    @Test
    void singleMessageIsItsOwnViolation() {
        KbImportException exception = new KbImportException("only one");

        assertThat(exception).hasMessage("only one");
        assertThat(exception.violations()).containsExactly("only one");
    }

    @Test
    void summarizesAFewViolationsInFull() {
        KbImportException exception = new KbImportException(List.of("a", "b"));

        assertThat(exception).hasMessage("2 violations: a; b");
    }

    @Test
    void capsTheListedViolationsButKeepsAllOfThem() {
        var many = IntStream.range(0, 60).mapToObj(i -> "v" + i).toList();

        KbImportException exception = new KbImportException(many);

        assertThat(exception.violations()).hasSize(60);
        assertThat(exception.getMessage()).startsWith("60 violations, first 50: v0; v1");
        assertThat(exception.getMessage()).doesNotContain("v50");
    }
}
