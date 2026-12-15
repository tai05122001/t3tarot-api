package vn.t3tarot.api.content.kbadmin.service;

import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;
import vn.t3tarot.api.content.kbadmin.dto.response.MeaningDetailResponse;
import vn.t3tarot.api.content.kbadmin.dto.response.SenseResponse;
import vn.t3tarot.api.content.kbadmin.entity.MeaningDetail;
import vn.t3tarot.api.content.kbadmin.entity.MeaningSummary;

@Component
@RequiredArgsConstructor
class MeaningResponseMapper {

    private static final TypeReference<List<SenseResponse>> SENSES = new TypeReference<>() { };

    private final JsonMapper jsonMapper;

    MeaningDetailResponse detail(MeaningDetail detail) {
        MeaningSummary summary = detail.summary();
        List<SenseResponse> senses = jsonMapper.readValue(detail.sensesJson(), SENSES);
        return new MeaningDetailResponse(
                summary.id(),
                summary.cardId(),
                summary.cardCode(),
                summary.orientation(),
                summary.topic(),
                summary.status(),
                summary.draftedBy(),
                summary.reviewedBy(),
                summary.reviewedAt(),
                summary.publishedAt(),
                summary.updatedAt(),
                detail.keywords(),
                detail.body(),
                senses,
                detail.reviewNote());
    }
}
