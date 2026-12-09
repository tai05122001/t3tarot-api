package vn.t3tarot.api.content.kbimport.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.UnaryOperator;
import org.junit.jupiter.api.Test;
import vn.t3tarot.api.content.CardOrientation;
import vn.t3tarot.api.content.kbimport.enumeration.SenseType;
import vn.t3tarot.api.content.kbimport.service.KbDraftFile.DraftCard;
import vn.t3tarot.api.content.kbimport.service.KbDraftFile.DraftMeaning;
import vn.t3tarot.api.content.kbimport.service.KbDraftFile.DraftSense;

class KbDraftValidatorTest {

    private static final Map<Integer, String> CODES = Map.of(0, "A", 1, "B");

    private final KbDraftValidator validator = new KbDraftValidator();

    private static DraftMeaning meaning() {
        return new DraftMeaning(
                List.of("k1", "k2"), "body", List.of(new DraftSense("CORE", "m1"), new DraftSense("OTHER", "m2")));
    }

    private static DraftCard card(int id, String code) {
        return new DraftCard(id, code, meaning(), meaning());
    }

    private static KbDraftFile file(DraftCard... cards) {
        return new KbDraftFile("GENERAL", "DRAFT", "ai-draft", List.of(cards));
    }

    private static KbDraftFile validFile() {
        return file(card(0, "A"), card(1, "B"));
    }

    private List<String> violationsOf(KbDraftFile... files) {
        List<String> violations = new ArrayList<>();
        assertThatThrownBy(() -> validator.validate(List.of(files), CODES))
                .isInstanceOfSatisfying(KbImportException.class, ex -> violations.addAll(ex.violations()));
        return violations;
    }

    private List<String> violationsOfCard(UnaryOperator<DraftCard> change) {
        return violationsOf(file(change.apply(card(0, "A")), card(1, "B")));
    }

    @Test
    void acceptsACompleteSetAndKeepsTheFileAuthor() {
        List<MeaningDraft> drafts = validator.validate(List.of(validFile()), CODES);

        assertThat(drafts).hasSize(4);
        assertThat(drafts).extracting(MeaningDraft::draftedBy).containsOnly("ai-draft");
        assertThat(drafts).extracting(MeaningDraft::orientation)
                .containsExactlyInAnyOrder(
                        CardOrientation.UPRIGHT, CardOrientation.REVERSED,
                        CardOrientation.UPRIGHT, CardOrientation.REVERSED);
        MeaningDraft first = drafts.getFirst();
        assertThat(first.keywords()).containsExactly("k1", "k2");
        assertThat(first.senses())
                .containsExactly(
                        new MeaningDraft.Sense(SenseType.CORE, "m1"), new MeaningDraft.Sense(SenseType.OTHER, "m2"));
    }

    @Test
    void acceptsCardsSplitAcrossFiles() {
        List<MeaningDraft> drafts = validator.validate(List.of(file(card(0, "A")), file(card(1, "B"))), CODES);

        assertThat(drafts).hasSize(4);
    }

    @Test
    void reportsACardMissingFromTheDrafts() {
        assertThat(violationsOf(file(card(0, "A")))).containsExactly("card 1 is missing from the drafts");
    }

    @Test
    void reportsADuplicatedId() {
        assertThat(violationsOf(file(card(0, "A"), card(0, "A"), card(1, "B"))))
                .containsExactly("card 0: duplicated id");
    }

    @Test
    void reportsADuplicatedIdAcrossFiles() {
        assertThat(violationsOf(file(card(0, "A"), card(1, "B")), file(card(1, "B"))))
                .containsExactly("card 1: duplicated id");
    }

    @Test
    void reportsAnIdOutsideTheCardTable() {
        assertThat(violationsOf(file(card(0, "A"), card(1, "B"), card(9, "Z"))))
                .containsExactly("card 9: id does not exist in the card table");
    }

    @Test
    void reportsAMissingId() {
        assertThat(violationsOf(file(card(0, "A"), card(1, "B"), new DraftCard(null, "C", meaning(), meaning()))))
                .containsExactly("file#0 card#2: id is missing");
    }

    @Test
    void reportsACodeThatDiffersFromTheCardTable() {
        assertThat(violationsOfCard(c -> new DraftCard(c.id(), "X", c.upright(), c.reversed())))
                .containsExactly("card 0: code does not match the card table");
    }

    @Test
    void reportsAMissingOrientation() {
        assertThat(violationsOfCard(c -> new DraftCard(c.id(), c.code(), c.upright(), null)))
                .containsExactly("card 0 REVERSED: orientation is missing");
        assertThat(violationsOfCard(c -> new DraftCard(c.id(), c.code(), null, c.reversed())))
                .containsExactly("card 0 UPRIGHT: orientation is missing");
    }

    @Test
    void reportsABlankBody() {
        DraftMeaning blank = new DraftMeaning(List.of("k"), "  ", List.of(new DraftSense("CORE", "m")));
        assertThat(violationsOfCard(c -> new DraftCard(c.id(), c.code(), blank, c.reversed())))
                .containsExactly("card 0 UPRIGHT: body is blank");
        DraftMeaning missing = new DraftMeaning(List.of("k"), null, List.of(new DraftSense("CORE", "m")));
        assertThat(violationsOfCard(c -> new DraftCard(c.id(), c.code(), c.upright(), missing)))
                .containsExactly("card 0 REVERSED: body is blank");
    }

    @Test
    void reportsEmptyOrBlankKeywords() {
        DraftMeaning empty = new DraftMeaning(List.of(), "b", List.of(new DraftSense("CORE", "m")));
        assertThat(violationsOfCard(c -> new DraftCard(c.id(), c.code(), empty, c.reversed())))
                .containsExactly("card 0 UPRIGHT: keywords is empty");
        DraftMeaning missing = new DraftMeaning(null, "b", List.of(new DraftSense("CORE", "m")));
        assertThat(violationsOfCard(c -> new DraftCard(c.id(), c.code(), missing, c.reversed())))
                .containsExactly("card 0 UPRIGHT: keywords is empty");
        List<String> withBlank = new ArrayList<>(List.of("ok"));
        withBlank.add(" ");
        DraftMeaning blank = new DraftMeaning(withBlank, "b", List.of(new DraftSense("CORE", "m")));
        assertThat(violationsOfCard(c -> new DraftCard(c.id(), c.code(), blank, c.reversed())))
                .containsExactly("card 0 UPRIGHT: keyword#1 is blank");
    }

    @Test
    void reportsEmptySenses() {
        DraftMeaning empty = new DraftMeaning(List.of("k"), "b", List.of());
        assertThat(violationsOfCard(c -> new DraftCard(c.id(), c.code(), empty, c.reversed())))
                .containsExactly("card 0 UPRIGHT: senses is empty");
        DraftMeaning missing = new DraftMeaning(List.of("k"), "b", null);
        assertThat(violationsOfCard(c -> new DraftCard(c.id(), c.code(), missing, c.reversed())))
                .containsExactly("card 0 UPRIGHT: senses is empty");
    }

    @Test
    void reportsASenseTypeOutsideTheAllowedSet() {
        DraftMeaning unknown = new DraftMeaning(List.of("k"), "b", List.of(new DraftSense("core", "m")));
        assertThat(violationsOfCard(c -> new DraftCard(c.id(), c.code(), unknown, c.reversed())))
                .containsExactly("card 0 UPRIGHT sense#0: type is not allowed");
        DraftMeaning missing = new DraftMeaning(List.of("k"), "b", List.of(new DraftSense(null, "m")));
        assertThat(violationsOfCard(c -> new DraftCard(c.id(), c.code(), missing, c.reversed())))
                .containsExactly("card 0 UPRIGHT sense#0: type is not allowed");
    }

    @Test
    void reportsABlankSenseMeaningAndAnEmptySense() {
        DraftMeaning blank = new DraftMeaning(List.of("k"), "b", List.of(new DraftSense("CORE", " ")));
        assertThat(violationsOfCard(c -> new DraftCard(c.id(), c.code(), blank, c.reversed())))
                .containsExactly("card 0 UPRIGHT sense#0: meaning is blank");
        List<DraftSense> withNull = new ArrayList<>();
        withNull.add(null);
        DraftMeaning empty = new DraftMeaning(List.of("k"), "b", withNull);
        assertThat(violationsOfCard(c -> new DraftCard(c.id(), c.code(), empty, c.reversed())))
                .containsExactly("card 0 UPRIGHT sense#0: sense is empty");
    }

    @Test
    void reportsAWrongTopicStatusOrAuthor() {
        KbDraftFile wrong = new KbDraftFile("LOVE", "PUBLISHED", " ", validFile().cards());

        assertThat(violationsOf(wrong))
                .containsExactly(
                        "file#0: topic must be GENERAL",
                        "file#0: status must be DRAFT",
                        "file#0: draftedBy must be non-blank and at most 64 chars");
        KbDraftFile tooLong = new KbDraftFile("GENERAL", "DRAFT", "x".repeat(65), validFile().cards());
        assertThat(violationsOf(tooLong)).containsExactly("file#0: draftedBy must be non-blank and at most 64 chars");
    }

    @Test
    void reportsAnEmptyCardList() {
        assertThat(violationsOf(new KbDraftFile("GENERAL", "DRAFT", "ai-draft", List.of()), validFile()))
                .containsExactly("file#0: cards is empty");
        assertThat(violationsOf(new KbDraftFile("GENERAL", "DRAFT", "ai-draft", null), validFile()))
                .containsExactly("file#0: cards is empty");
    }

    @Test
    void reportsAnEmptyFile() {
        List<KbDraftFile> files = new ArrayList<>();
        files.add(null);
        files.add(validFile());
        List<String> violations = new ArrayList<>();

        assertThatThrownBy(() -> validator.validate(files, CODES))
                .isInstanceOfSatisfying(KbImportException.class, ex -> violations.addAll(ex.violations()));

        assertThat(violations).containsExactly("file#0: file is empty");
    }

    @Test
    void reportsANullCardEntry() {
        List<DraftCard> cards = new ArrayList<>(List.of(card(0, "A"), card(1, "B")));
        cards.add(null);

        assertThat(violationsOf(new KbDraftFile("GENERAL", "DRAFT", "ai-draft", cards)))
                .containsExactly("file#0 card#2: id is missing");
    }

    @Test
    void collectsEveryViolationInsteadOfStoppingAtTheFirst() {
        DraftMeaning broken = new DraftMeaning(List.of(), " ", List.of());

        assertThat(violationsOfCard(c -> new DraftCard(c.id(), "X", broken, broken)))
                .containsExactly(
                        "card 0: code does not match the card table",
                        "card 0 UPRIGHT: keywords is empty",
                        "card 0 UPRIGHT: body is blank",
                        "card 0 UPRIGHT: senses is empty",
                        "card 0 REVERSED: keywords is empty",
                        "card 0 REVERSED: body is blank",
                        "card 0 REVERSED: senses is empty");
    }
}
