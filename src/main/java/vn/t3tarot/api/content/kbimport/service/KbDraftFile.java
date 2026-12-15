package vn.t3tarot.api.content.kbimport.service;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import java.util.List;

@JsonIgnoreProperties(ignoreUnknown = true)
record KbDraftFile(String topic, String status, String draftedBy, List<DraftCard> cards) {

    @JsonIgnoreProperties(ignoreUnknown = true)
    record DraftCard(Integer id, String code, DraftMeaning upright, DraftMeaning reversed) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record DraftMeaning(List<String> keywordsVi, String body, List<DraftSense> senses) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record DraftSense(String type, String summaryVi) {
    }
}
