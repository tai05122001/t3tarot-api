package vn.t3tarot.api.content.kbadmin.config;

import static org.assertj.core.api.Assertions.assertThat;

import jakarta.validation.Validation;
import jakarta.validation.Validator;
import java.util.Set;
import org.junit.jupiter.api.Test;
import vn.t3tarot.api.content.MeaningTopic;

class KbAdminPropertiesTest {

    private static final Validator VALIDATOR =
            Validation.buildDefaultValidatorFactory().getValidator();

    private static KbAdminProperties properties(Set<MeaningTopic> topics, int bulkMaxSize, Set<Integer> sensitive) {
        return new KbAdminProperties(topics, bulkMaxSize, sensitive);
    }

    @Test
    void acceptsDefaults() {
        KbAdminProperties valid = properties(Set.of(MeaningTopic.GENERAL), 50, Set.of(13, 15, 16));

        assertThat(VALIDATOR.validate(valid)).isEmpty();
    }

    @Test
    void marksConfiguredCardsAsSensitive() {
        KbAdminProperties valid = properties(Set.of(MeaningTopic.GENERAL), 50, Set.of(13, 15, 16));

        assertThat(valid.isSensitive(13)).isTrue();
        assertThat(valid.isSensitive(22)).isFalse();
    }

    @Test
    void rejectsEmptyRequiredTopics() {
        assertThat(VALIDATOR.validate(properties(Set.of(), 50, Set.of()))).isNotEmpty();
    }

    @Test
    void rejectsBulkSizeOutsideOneToNineHundredThirtySix() {
        assertThat(VALIDATOR.validate(properties(Set.of(MeaningTopic.GENERAL), 0, Set.of()))).isNotEmpty();
        assertThat(VALIDATOR.validate(properties(Set.of(MeaningTopic.GENERAL), 937, Set.of()))).isNotEmpty();
        assertThat(VALIDATOR.validate(properties(Set.of(MeaningTopic.GENERAL), 1, Set.of()))).isEmpty();
        assertThat(VALIDATOR.validate(properties(Set.of(MeaningTopic.GENERAL), 936, Set.of()))).isEmpty();
    }

    @Test
    void rejectsSensitiveCardIdsOutsideTheDeck() {
        assertThat(VALIDATOR.validate(properties(Set.of(MeaningTopic.GENERAL), 50, Set.of(78)))).isNotEmpty();
        assertThat(VALIDATOR.validate(properties(Set.of(MeaningTopic.GENERAL), 50, Set.of(-1)))).isNotEmpty();
    }
}
