package vn.t3tarot.api.content.kbadmin.entity;

import java.util.List;

public record MeaningDetail(
        MeaningSummary summary, List<String> keywords, String body, String sensesJson, String reviewNote) {

    public MeaningDetail {
        keywords = List.copyOf(keywords);
    }
}
