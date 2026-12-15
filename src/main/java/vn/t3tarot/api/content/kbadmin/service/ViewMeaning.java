package vn.t3tarot.api.content.kbadmin.service;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import vn.t3tarot.api.common.constant.CommonErrorCode;
import vn.t3tarot.api.common.error.ApiException;
import vn.t3tarot.api.content.kbadmin.dto.response.MeaningDetailResponse;
import vn.t3tarot.api.content.kbadmin.repository.KbMeaningRepository;

@Component
@RequiredArgsConstructor
@Transactional(readOnly = true)
class ViewMeaning {

    private final KbMeaningRepository meanings;
    private final MeaningResponseMapper mapper;

    MeaningDetailResponse execute(int versionId, long meaningId) {
        return meanings.find(versionId, meaningId)
                .map(mapper::detail)
                .orElseThrow(() -> new ApiException(CommonErrorCode.NOT_FOUND));
    }
}
