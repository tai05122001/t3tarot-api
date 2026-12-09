package vn.t3tarot.api.content.kbimport.service;

import java.util.List;
import vn.t3tarot.api.content.CardOrientation;
import vn.t3tarot.api.content.kbimport.enumeration.SenseType;

record MeaningDraft(
        int cardId,
        CardOrientation orientation,
        List<String> keywords,
        String body,
        List<Sense> senses,
        String draftedBy) {

    record Sense(SenseType type, String meaning) {
    }
}
