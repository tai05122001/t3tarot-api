package vn.t3tarot.api.content.kbadmin.service;

import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import vn.t3tarot.api.common.constant.CommonErrorCode;
import vn.t3tarot.api.common.error.ApiException;
import vn.t3tarot.api.common.web.PageQuery;
import vn.t3tarot.api.common.web.PageResponse;
import vn.t3tarot.api.content.kbadmin.dto.response.MeaningSummaryResponse;
import vn.t3tarot.api.content.kbadmin.entity.MeaningFilter;
import vn.t3tarot.api.content.kbadmin.repository.ContentVersionRepository;
import vn.t3tarot.api.content.kbadmin.repository.KbMeaningRepository;

@Component
@RequiredArgsConstructor
@Transactional(readOnly = true)
class ListMeanings {

    private final ContentVersionRepository versions;
    private final KbMeaningRepository meanings;

    PageResponse<MeaningSummaryResponse> execute(int versionId, MeaningFilter filter, PageQuery pageQuery) {
        versions.find(versionId).orElseThrow(() -> new ApiException(CommonErrorCode.NOT_FOUND));
        long totalItems = meanings.count(versionId, filter);
        List<MeaningSummaryResponse> items = meanings.findPage(versionId, filter, pageQuery.size(), pageQuery.offset())
                .stream()
                .map(MeaningSummaryResponse::from)
                .toList();
        return PageResponse.of(items, pageQuery, totalItems);
    }
}
