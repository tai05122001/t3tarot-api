package vn.t3tarot.api.reading.spread.dto.request;

import static org.assertj.core.api.Assertions.assertThat;

import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import vn.t3tarot.api.content.MeaningTopic;
import vn.t3tarot.api.reading.history.enumeration.SpreadType;
import vn.t3tarot.api.reading.history.enumeration.TimeFrame;

class CreateSpreadReadingRequestTest {

    private static ValidatorFactory factory;
    private static Validator validator;

    @BeforeAll
    static void createValidator() {
        factory = Validation.buildDefaultValidatorFactory();
        validator = factory.getValidator();
    }

    @AfterAll
    static void closeValidator() {
        factory.close();
    }

    private static CreateSpreadReadingRequest valid() {
        return new CreateSpreadReadingRequest(
                SpreadType.THREE_CARD, MeaningTopic.LOVE, TimeFrame.ONE_MONTH, "Placeholder question", 1, List.of(1, 2, 3));
    }

    private static Set<String> violatedProperties(CreateSpreadReadingRequest request) {
        return validator.validate(request).stream()
                .map(ConstraintViolation::getPropertyPath)
                .map(path -> path.toString().split("\\.")[0])
                .collect(Collectors.toSet());
    }

    @Test
    void acceptsAWellFormedRequest() {
        assertThat(validator.validate(valid())).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(strings = {"", " ", "   \t\n  "})
    void rejectsABlankQuestion(String question) {
        CreateSpreadReadingRequest request = new CreateSpreadReadingRequest(
                SpreadType.ONE_CARD, MeaningTopic.GENERAL, TimeFrame.ONE_WEEK, question, 1, List.of(1));

        assertThat(violatedProperties(request)).containsExactly("question");
    }

    @Test
    void rejectsAMissingQuestion() {
        CreateSpreadReadingRequest request = new CreateSpreadReadingRequest(
                SpreadType.ONE_CARD, MeaningTopic.GENERAL, TimeFrame.ONE_WEEK, null, 1, List.of(1));

        assertThat(violatedProperties(request)).containsExactly("question");
    }

    @Test
    void acceptsAQuestionOfExactlyTheMaximumLength() {
        CreateSpreadReadingRequest request = new CreateSpreadReadingRequest(
                SpreadType.ONE_CARD, MeaningTopic.GENERAL, TimeFrame.ONE_WEEK, "a".repeat(500), 1, List.of(1));

        assertThat(validator.validate(request)).isEmpty();
    }

    @Test
    void rejectsAQuestionOneCharacterOverTheMaximum() {
        CreateSpreadReadingRequest request = new CreateSpreadReadingRequest(
                SpreadType.ONE_CARD, MeaningTopic.GENERAL, TimeFrame.ONE_WEEK, "a".repeat(501), 1, List.of(1));

        assertThat(violatedProperties(request)).containsExactly("question");
    }

    @Test
    void rejectsAQuestionWithANullCharacterWhichTheDatabaseCannotStore() {
        CreateSpreadReadingRequest request = new CreateSpreadReadingRequest(
                SpreadType.ONE_CARD, MeaningTopic.GENERAL, TimeFrame.ONE_WEEK, "bad" + (char) 0 + "text", 1, List.of(1));

        assertThat(violatedProperties(request)).containsExactly("question");
    }

    @Test
    void rejectsMissingRequiredFields() {
        CreateSpreadReadingRequest request =
                new CreateSpreadReadingRequest(null, null, null, "Placeholder question", null, null);

        assertThat(violatedProperties(request))
                .containsExactlyInAnyOrder("spreadType", "topic", "horizon", "questionLimit", "picked");
    }

    @Test
    void rejectsPickedIndexesOutsideTheDeck() {
        CreateSpreadReadingRequest below = new CreateSpreadReadingRequest(
                SpreadType.THREE_CARD, MeaningTopic.LOVE, TimeFrame.ONE_MONTH, "Placeholder question", 1, List.of(-1, 2, 3));
        CreateSpreadReadingRequest above = new CreateSpreadReadingRequest(
                SpreadType.THREE_CARD, MeaningTopic.LOVE, TimeFrame.ONE_MONTH, "Placeholder question", 1, List.of(1, 2, 78));

        assertThat(violatedProperties(below)).containsExactly("picked[0]");
        assertThat(violatedProperties(above)).containsExactly("picked[2]");
    }

    @Test
    void rejectsANullPickedElement() {
        List<Integer> picked = new ArrayList<>();
        picked.add(1);
        picked.add(null);
        picked.add(3);
        CreateSpreadReadingRequest request = new CreateSpreadReadingRequest(
                SpreadType.THREE_CARD, MeaningTopic.LOVE, TimeFrame.ONE_MONTH, "Placeholder question", 1, picked);

        assertThat(violatedProperties(request)).containsExactly("picked[1]");
    }

    @Test
    void rejectsAnEmptyPickedListAndOneLongerThanTheBiggestSpread() {
        CreateSpreadReadingRequest empty = new CreateSpreadReadingRequest(
                SpreadType.ONE_CARD, MeaningTopic.GENERAL, TimeFrame.ONE_WEEK, "Placeholder question", 1, List.of());
        CreateSpreadReadingRequest tooLong = new CreateSpreadReadingRequest(
                SpreadType.ONE_CARD,
                MeaningTopic.GENERAL,
                TimeFrame.ONE_WEEK,
                "Placeholder question",
                1,
                List.of(0, 1, 2, 3, 4, 5, 6, 7));

        assertThat(violatedProperties(empty)).containsExactly("picked");
        assertThat(violatedProperties(tooLong)).containsExactly("picked");
    }

    @Test
    void keepsTheQuestionAndPickedCardsOutOfToString() {
        String text = valid().toString();

        assertThat(text).doesNotContain("Placeholder").doesNotContain("picked").contains("THREE_CARD");
    }
}
