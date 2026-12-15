package vn.t3tarot.api.content.kbadmin.entity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.Test;

class BulkSelectionTest {

    private static final MeaningFilter ANY = new MeaningFilter(null, null, null, null);

    @Test
    void keepsIdOrderAndDropsDuplicates() {
        BulkSelection selection = BulkSelection.of(List.of(30L, 10L, 30L, 20L), null);

        assertThat(selection.meaningIds()).containsExactly(30L, 10L, 20L);
        assertThat(selection.hasIds()).isTrue();
        assertThat(selection.hasFilter()).isFalse();
        assertThat(selection.isExactlyOneMode()).isTrue();
    }

    @Test
    void filterOnlySelectionIsExactlyOneMode() {
        BulkSelection selection = BulkSelection.of(null, ANY);

        assertThat(selection.meaningIds()).isEmpty();
        assertThat(selection.hasFilter()).isTrue();
        assertThat(selection.isExactlyOneMode()).isTrue();
    }

    @Test
    void bothModesAreNotExactlyOneMode() {
        assertThat(BulkSelection.of(List.of(1L), ANY).isExactlyOneMode()).isFalse();
    }

    @Test
    void neitherModeIsNotExactlyOneMode() {
        assertThat(BulkSelection.of(null, null).isExactlyOneMode()).isFalse();
        assertThat(BulkSelection.of(List.of(), null).isExactlyOneMode()).isFalse();
    }

    @Test
    void idsAreReadOnly() {
        BulkSelection selection = BulkSelection.of(Arrays.asList(1L, 2L), null);

        assertThatThrownBy(() -> selection.meaningIds().add(3L)).isInstanceOf(UnsupportedOperationException.class);
    }
}
