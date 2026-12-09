package vn.t3tarot.api.content.kbimport.service;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.stereotype.Component;
import vn.t3tarot.api.content.CardOrientation;
import vn.t3tarot.api.content.kbimport.enumeration.SenseType;
import vn.t3tarot.api.content.kbimport.service.KbDraftFile.DraftCard;
import vn.t3tarot.api.content.kbimport.service.KbDraftFile.DraftMeaning;
import vn.t3tarot.api.content.kbimport.service.KbDraftFile.DraftSense;

@Component
class KbDraftValidator {

    private static final String EXPECTED_TOPIC = "GENERAL";
    private static final String EXPECTED_STATUS = "DRAFT";
    private static final int MAX_DRAFTED_BY_LENGTH = 64;

    List<MeaningDraft> validate(List<KbDraftFile> files, Map<Integer, String> cardCodes) {
        List<String> violations = new ArrayList<>();
        List<MeaningDraft> drafts = new ArrayList<>();
        Set<Integer> seenIds = new HashSet<>();
        for (int index = 0; index < files.size(); index++) {
            validateFile(files.get(index), "file#" + index, cardCodes, seenIds, drafts, violations);
        }
        for (Integer cardId : cardCodes.keySet()) {
            if (!seenIds.contains(cardId)) {
                violations.add("card " + cardId + " is missing from the drafts");
            }
        }
        if (!violations.isEmpty()) {
            throw new KbImportException(violations);
        }
        return drafts;
    }

    private void validateFile(
            KbDraftFile file,
            String fileLabel,
            Map<Integer, String> cardCodes,
            Set<Integer> seenIds,
            List<MeaningDraft> drafts,
            List<String> violations) {
        if (file == null) {
            violations.add(fileLabel + ": file is empty");
            return;
        }
        if (!EXPECTED_TOPIC.equals(file.topic())) {
            violations.add(fileLabel + ": topic must be " + EXPECTED_TOPIC);
        }
        if (!EXPECTED_STATUS.equals(file.status())) {
            violations.add(fileLabel + ": status must be " + EXPECTED_STATUS);
        }
        if (!isDraftedByValid(file.draftedBy())) {
            violations.add(fileLabel + ": draftedBy must be non-blank and at most " + MAX_DRAFTED_BY_LENGTH + " chars");
        }
        if (file.cards() == null || file.cards().isEmpty()) {
            violations.add(fileLabel + ": cards is empty");
            return;
        }
        for (int position = 0; position < file.cards().size(); position++) {
            validateCard(file.cards().get(position), fileLabel + " card#" + position, file.draftedBy(),
                    cardCodes, seenIds, drafts, violations);
        }
    }

    private boolean isDraftedByValid(String draftedBy) {
        return draftedBy != null && !draftedBy.isBlank() && draftedBy.length() <= MAX_DRAFTED_BY_LENGTH;
    }

    private void validateCard(
            DraftCard card,
            String cardLabel,
            String draftedBy,
            Map<Integer, String> cardCodes,
            Set<Integer> seenIds,
            List<MeaningDraft> drafts,
            List<String> violations) {
        if (card == null || card.id() == null) {
            violations.add(cardLabel + ": id is missing");
            return;
        }
        int cardId = card.id();
        String tableCode = cardCodes.get(cardId);
        if (tableCode == null) {
            violations.add("card " + cardId + ": id does not exist in the card table");
            return;
        }
        if (!seenIds.add(cardId)) {
            violations.add("card " + cardId + ": duplicated id");
            return;
        }
        if (!tableCode.equals(card.code())) {
            violations.add("card " + cardId + ": code does not match the card table");
        }
        boolean draftedByValid = isDraftedByValid(draftedBy);
        addMeaning(card.upright(), CardOrientation.UPRIGHT, cardId, draftedBy, draftedByValid, drafts, violations);
        addMeaning(card.reversed(), CardOrientation.REVERSED, cardId, draftedBy, draftedByValid, drafts, violations);
    }

    private void addMeaning(
            DraftMeaning meaning,
            CardOrientation orientation,
            int cardId,
            String draftedBy,
            boolean draftedByValid,
            List<MeaningDraft> drafts,
            List<String> violations) {
        String label = "card " + cardId + " " + orientation;
        if (meaning == null) {
            violations.add(label + ": orientation is missing");
            return;
        }
        int before = violations.size();
        List<String> keywords = validKeywords(meaning.keywordsVi(), label, violations);
        if (meaning.body() == null || meaning.body().isBlank()) {
            violations.add(label + ": body is blank");
        }
        List<MeaningDraft.Sense> senses = validSenses(meaning.senses(), label, violations);
        if (violations.size() == before && draftedByValid) {
            drafts.add(new MeaningDraft(cardId, orientation, keywords, meaning.body(), senses, draftedBy));
        }
    }

    private List<String> validKeywords(List<String> keywords, String label, List<String> violations) {
        if (keywords == null || keywords.isEmpty()) {
            violations.add(label + ": keywords is empty");
            return List.of();
        }
        for (int index = 0; index < keywords.size(); index++) {
            String keyword = keywords.get(index);
            if (keyword == null || keyword.isBlank()) {
                violations.add(label + ": keyword#" + index + " is blank");
            }
        }
        return keywords;
    }

    private List<MeaningDraft.Sense> validSenses(List<DraftSense> senses, String label, List<String> violations) {
        if (senses == null || senses.isEmpty()) {
            violations.add(label + ": senses is empty");
            return List.of();
        }
        List<MeaningDraft.Sense> valid = new ArrayList<>();
        for (int index = 0; index < senses.size(); index++) {
            DraftSense sense = senses.get(index);
            String senseLabel = label + " sense#" + index;
            if (sense == null) {
                violations.add(senseLabel + ": sense is empty");
                continue;
            }
            SenseType type = SenseType.parse(sense.type()).orElse(null);
            if (type == null) {
                violations.add(senseLabel + ": type is not allowed");
            }
            if (sense.summaryVi() == null || sense.summaryVi().isBlank()) {
                violations.add(senseLabel + ": meaning is blank");
            } else if (type != null) {
                valid.add(new MeaningDraft.Sense(type, sense.summaryVi()));
            }
        }
        return valid;
    }
}
