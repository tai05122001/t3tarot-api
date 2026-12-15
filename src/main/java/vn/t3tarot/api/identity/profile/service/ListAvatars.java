package vn.t3tarot.api.identity.profile.service;

import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import vn.t3tarot.api.common.constant.CommonErrorCode;
import vn.t3tarot.api.common.error.ApiException;
import vn.t3tarot.api.identity.profile.config.ProfileProperties;
import vn.t3tarot.api.identity.profile.dto.response.AvatarListResponse;
import vn.t3tarot.api.identity.profile.entity.AvatarSelection;
import vn.t3tarot.api.identity.profile.repository.ProfileRepository;

@Component
@RequiredArgsConstructor
@Transactional(readOnly = true)
class ListAvatars {

    private final ProfileProperties properties;
    private final ProfileRepository profiles;

    AvatarListResponse execute(UUID userId) {
        AvatarSelection selection = profiles.findActiveAvatarSelection(userId)
                .orElseThrow(() -> new ApiException(CommonErrorCode.FORBIDDEN));
        return new AvatarListResponse(properties.orderedAvatarCodes(), selection.selectedCode());
    }
}
