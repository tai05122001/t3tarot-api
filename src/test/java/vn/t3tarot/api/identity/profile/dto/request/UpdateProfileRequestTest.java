package vn.t3tarot.api.identity.profile.dto.request;

import static org.assertj.core.api.Assertions.assertThat;

import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import java.util.Set;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import vn.t3tarot.api.identity.profile.enumeration.ReversalMode;

class UpdateProfileRequestTest {

    private static final ValidatorFactory FACTORY = Validation.buildDefaultValidatorFactory();
    private static final Validator VALIDATOR = FACTORY.getValidator();
    private static final String EMOJI = new String(Character.toChars(0x1F52E));

    @AfterAll
    static void closeFactory() {
        FACTORY.close();
    }

    private static Set<String> violatedConstraints(String displayName) {
        Set<ConstraintViolation<UpdateProfileRequest>> violations =
                VALIDATOR.validate(new UpdateProfileRequest(displayName, null, null, null, null));
        return violations.stream()
                .map(violation -> violation.getConstraintDescriptor().getAnnotation().annotationType().getSimpleName())
                .collect(java.util.stream.Collectors.toSet());
    }

    @Test
    void trimsSurroundingWhitespaceOfTheDisplayName() {
        assertThat(new UpdateProfileRequest("  Placeholder name \t\n", null, null, null, null).displayName())
                .isEqualTo("Placeholder name");
    }

    @Test
    void keepsAnAbsentDisplayNameAbsent() {
        assertThat(new UpdateProfileRequest(null, ReversalMode.OFF, null, null, null).displayName()).isNull();
    }

    @Test
    void reportsNoChangeWhenBothFieldsAreAbsent() {
        assertThat(new UpdateProfileRequest(null, null, null, null, null).hasChanges()).isFalse();
    }

    @Test
    void reportsAChangeWhenAnyFieldCarriesAValue() {
        assertThat(new UpdateProfileRequest("name", null, null, null, null).hasChanges()).isTrue();
        assertThat(new UpdateProfileRequest(null, ReversalMode.BLOCKED, null, null, null).hasChanges()).isTrue();
        assertThat(new UpdateProfileRequest("", null, null, null, null).hasChanges()).isTrue();
    }

    @Test
    void doesNotPrintTheDisplayName() {
        assertThat(new UpdateProfileRequest("secret name", ReversalMode.OFF, null, null, null).toString())
                .doesNotContain("secret name")
                .contains("OFF");
    }

    @Test
    void acceptsAbsentAndOrdinaryNames() {
        assertThat(violatedConstraints(null)).isEmpty();
        assertThat(violatedConstraints("Nguyen Van A")).isEmpty();
        assertThat(violatedConstraints("Trần Thị B")).isEmpty();
    }

    @Test
    void acceptsExactlyFortyCodePointsEvenWhenTheyAreSurrogatePairs() {
        assertThat(violatedConstraints(EMOJI.repeat(40))).isEmpty();
        assertThat(violatedConstraints("a".repeat(40))).isEmpty();
    }

    @Test
    void rejectsMoreThanFortyCodePoints() {
        assertThat(violatedConstraints(EMOJI.repeat(41))).containsExactly("CodePointLength");
        assertThat(violatedConstraints("a".repeat(41))).containsExactly("CodePointLength");
    }

    @Test
    void rejectsANameThatIsEmptyAfterTrimming() {
        assertThat(violatedConstraints("")).containsExactly("CodePointLength");
        assertThat(violatedConstraints("   \t ")).containsExactly("CodePointLength");
    }

    @ParameterizedTest
    @ValueSource(strings = {"a\nb", "a\rb", "a\tb", "a\u0000b", "a\u0007b", "a\u007fb", "a\u0085b", "a b", "a b"})
    void rejectsControlCharactersAndLineBreaksInside(String displayName) {
        assertThat(violatedConstraints(displayName)).containsExactly("Pattern");
    }

    @Test
    void allowsTheZeroWidthJoinerOfEmojiSequences() {
        assertThat(violatedConstraints("a‍b")).isEmpty();
    }
}
