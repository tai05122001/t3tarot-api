package vn.t3tarot.api.identity.profile.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.boot.context.properties.source.MapConfigurationPropertySource;

class ProfilePropertiesTest {

    private static final ValidatorFactory FACTORY = Validation.buildDefaultValidatorFactory();
    private static final Validator VALIDATOR = FACTORY.getValidator();

    @AfterAll
    static void closeFactory() {
        FACTORY.close();
    }

    @Test
    void allowsExactlyTheConfiguredCodes() {
        ProfileProperties properties = new ProfileProperties(Set.of("AVATAR_01", "star-2"));

        assertThat(properties.isAvatarAllowed("AVATAR_01")).isTrue();
        assertThat(properties.isAvatarAllowed("star-2")).isTrue();
        assertThat(properties.isAvatarAllowed("avatar_01")).isFalse();
        assertThat(properties.isAvatarAllowed("AVATAR_01 ")).isFalse();
        assertThat(properties.isAvatarAllowed("AVATAR_02")).isFalse();
        assertThat(properties.isAvatarAllowed("")).isFalse();
    }

    @Test
    void treatsAMissingListAsEmptyAndRejectsIt() {
        ProfileProperties properties = new ProfileProperties(null);

        assertThat(properties.avatarCodes()).isEmpty();
        assertThat(VALIDATOR.validate(properties)).hasSize(1);
    }

    @Test
    void rejectsAnEmptyList() {
        assertThat(VALIDATOR.validate(new ProfileProperties(Set.of()))).hasSize(1);
    }

    @Test
    void rejectsCodesThatDoNotFitTheColumnOrUseOddCharacters() {
        assertThat(VALIDATOR.validate(new ProfileProperties(Set.of("A".repeat(33))))).hasSize(1);
        assertThat(VALIDATOR.validate(new ProfileProperties(Set.of("with space")))).hasSize(1);
        assertThat(VALIDATOR.validate(new ProfileProperties(Set.of("")))).hasSize(1);
    }

    @Test
    void acceptsCodesUpTo32CharactersOfLettersDigitsUnderscoreAndHyphen() {
        assertThat(VALIDATOR.validate(new ProfileProperties(Set.of("A".repeat(32), "a_B-9")))).isEmpty();
    }

    @Test
    void keepsTheOrderOfTheConfiguredCodesAndDropsDuplicates() {
        ProfileProperties properties =
                new ProfileProperties(new LinkedHashSet<>(List.of("Z_9", "A_1", "M_5", "A_1", "B_2")));

        assertThat(properties.orderedAvatarCodes()).containsExactly("Z_9", "A_1", "M_5", "B_2");
        assertThat(properties.avatarCodes()).containsExactly("Z_9", "A_1", "M_5", "B_2");
    }

    @Test
    void keepsTheOrderOfACommaSeparatedValueWhenBound() {
        Binder binder = new Binder(new MapConfigurationPropertySource(
                Map.of("t3tarot.identity.profile.avatar-codes", "Z_9, A_1,M_5,A_1,B_2")));

        ProfileProperties properties = binder.bind("t3tarot.identity.profile", ProfileProperties.class).get();

        assertThat(properties.orderedAvatarCodes()).containsExactly("Z_9", "A_1", "M_5", "B_2");
        assertThat(properties.isAvatarAllowed("M_5")).isTrue();
    }

    @Test
    void handsOutAnImmutableOrderedList() {
        ProfileProperties properties = new ProfileProperties(new LinkedHashSet<>(List.of("A_1", "B_2")));

        assertThatThrownBy(() -> properties.orderedAvatarCodes().add("C_3"))
                .isInstanceOf(UnsupportedOperationException.class);
        assertThatThrownBy(() -> properties.avatarCodes().add("C_3")).isInstanceOf(UnsupportedOperationException.class);
    }

    @Test
    void keepsAnImmutableCopyOfTheCodes() {
        HashSet<String> source = new HashSet<>(Set.of("AVATAR_01"));
        ProfileProperties properties = new ProfileProperties(source);
        source.add("AVATAR_02");

        assertThat(properties.isAvatarAllowed("AVATAR_02")).isFalse();
    }
}
