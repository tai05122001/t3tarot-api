package vn.t3tarot.api.content.kbadmin.service;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import vn.t3tarot.api.common.constant.CommonErrorCode;
import vn.t3tarot.api.common.error.ApiException;
import vn.t3tarot.api.content.kbadmin.enumeration.ContentVersionStatus;
import vn.t3tarot.api.content.kbadmin.repository.ContentVersionHotPathRepository;
import vn.t3tarot.api.content.shared.enumeration.ContentErrorCode;

@Component
@RequiredArgsConstructor
class ContentVersionGuard {

    private final ContentVersionHotPathRepository versions;

    void requireEditable(int versionId) {
        ContentVersionStatus status = versions.lockForShare(versionId)
                .orElseThrow(() -> new ApiException(CommonErrorCode.NOT_FOUND))
                .status();
        if (status != ContentVersionStatus.DRAFT) {
            throw new ApiException(ContentErrorCode.CONTENT_VERSION_NOT_EDITABLE);
        }
    }
}
