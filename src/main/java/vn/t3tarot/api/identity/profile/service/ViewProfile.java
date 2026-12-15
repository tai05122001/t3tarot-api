package vn.t3tarot.api.identity.profile.service;

import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import vn.t3tarot.api.common.constant.CommonErrorCode;
import vn.t3tarot.api.common.error.ApiException;
import vn.t3tarot.api.identity.profile.dto.response.ProfileResponse;
import vn.t3tarot.api.identity.profile.entity.Profile;
import vn.t3tarot.api.identity.profile.repository.ProfileRepository;
import vn.t3tarot.api.reading.ReadingApi;

@Component
@RequiredArgsConstructor
@Transactional(readOnly = true)
class ViewProfile {

    private final ProfileRepository profiles;
    private final ReadingApi readingApi;

    ProfileResponse execute(UUID userId) {
        Profile profile = profiles.findActive(userId).orElseThrow(() -> new ApiException(CommonErrorCode.FORBIDDEN));
        return ProfileResponse.from(profile, readingApi.countReadings(userId));
    }
}
