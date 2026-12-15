package vn.t3tarot.api.identity.profile.entity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDate;
import org.junit.jupiter.api.Test;
import vn.t3tarot.api.identity.profile.enumeration.ReversalMode;

class FieldAssignmentTest {

    @Test
    void anUnchangedFieldIsNotProvidedAndHasNoValue() {
        FieldAssignment<String> assignment = FieldAssignment.unchanged();

        assertThat(assignment.provided()).isFalse();
        assertThat(assignment.value()).isNull();
    }

    @Test
    void aClearedFieldIsProvidedWithoutValue() {
        FieldAssignment<String> assignment = FieldAssignment.clear();

        assertThat(assignment.provided()).isTrue();
        assertThat(assignment.value()).isNull();
    }

    @Test
    void aSetFieldIsProvidedWithItsValue() {
        FieldAssignment<LocalDate> assignment = FieldAssignment.set(LocalDate.of(1995, 8, 15));

        assertThat(assignment.provided()).isTrue();
        assertThat(assignment.value()).isEqualTo(LocalDate.of(1995, 8, 15));
    }

    @Test
    void distinguishesTheThreeStates() {
        assertThat(FieldAssignment.<String>unchanged()).isNotEqualTo(FieldAssignment.<String>clear());
        assertThat(FieldAssignment.<String>clear()).isNotEqualTo(FieldAssignment.set("x"));
        assertThat(FieldAssignment.<String>unchanged()).isNotEqualTo(FieldAssignment.set("x"));
    }

    @Test
    void refusesAValueOnAFieldThatIsNotProvided() {
        assertThatThrownBy(() -> new FieldAssignment<>(false, "value")).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void doesNotPrintTheValue() {
        assertThat(FieldAssignment.set("+84911111111").toString()).doesNotContain("+84911111111");
    }

    @Test
    void theProfileChangeDoesNotPrintPersonalData() {
        ProfileChange change = new ProfileChange(
                "Secret name",
                ReversalMode.OFF,
                FieldAssignment.set("+84911111111"),
                FieldAssignment.set("AVATAR_01"),
                FieldAssignment.set(LocalDate.of(1995, 8, 15)));

        assertThat(change.toString())
                .contains("OFF")
                .doesNotContain("+84911111111")
                .doesNotContain("1995")
                .doesNotContain("Secret");
    }
}
