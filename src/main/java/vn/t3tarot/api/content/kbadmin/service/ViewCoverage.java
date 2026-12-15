package vn.t3tarot.api.content.kbadmin.service;

import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import vn.t3tarot.api.common.constant.CommonErrorCode;
import vn.t3tarot.api.common.error.ApiException;
import vn.t3tarot.api.content.MeaningTopic;
import vn.t3tarot.api.content.kbadmin.dto.response.CoverageResponse;
import vn.t3tarot.api.content.kbadmin.dto.response.MissingSegmentResponse;
import vn.t3tarot.api.content.kbadmin.entity.ContentVersionSummary;
import vn.t3tarot.api.content.kbadmin.repository.ContentVersionRepository;
import vn.t3tarot.api.content.kbadmin.repository.KbMeaningRepository;

@Component
@RequiredArgsConstructor
@Transactional(readOnly = true)
class ViewCoverage {

    private final ContentVersionRepository versions;
    private final KbMeaningRepository meanings;
    private final CoverageCalculator coverage;

    CoverageResponse execute(int versionId) {
        ContentVersionSummary version = versions.find(versionId)
                .orElseThrow(() -> new ApiException(CommonErrorCode.NOT_FOUND));
        List<MeaningTopic> topics = coverage.requiredTopics();
        int required = coverage.requiredSegmentCount();
        int published = coverage.validPublishedCount(versionId);
        List<MissingSegmentResponse> missing = meanings.findMissing(versionId, topics).stream()
                .map(MissingSegmentResponse::from)
                .toList();
        return new CoverageResponse(
                version.id(),
                version.label(),
                version.status(),
                topics,
                required,
                published,
                coverage.isComplete(required, published),
                version.draftCount(),
                version.reviewedCount(),
                version.publishedCount(),
                missing);
    }
}
