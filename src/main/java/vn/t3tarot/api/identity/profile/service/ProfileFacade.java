package vn.t3tarot.api.identity.profile.service;

import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import vn.t3tarot.api.identity.profile.dto.request.UpdateProfileRequest;
import vn.t3tarot.api.identity.profile.dto.response.AvatarListResponse;
import vn.t3tarot.api.identity.profile.dto.response.ProfileResponse;

@Slf4j
@Service
@RequiredArgsConstructor
public class ProfileFacade {

    private final ViewProfile viewProfile;
    private final UpdateProfile updateProfile;
    private final ListAvatars listAvatars;

    public ProfileResponse view(UUID userId) {
        return viewProfile.execute(userId);
    }

    public AvatarListResponse listAvatars(UUID userId) {
        return listAvatars.execute(userId);
    }

    public ProfileResponse update(UUID userId, UpdateProfileRequest request) {
        ProfileResponse response = updateProfile.execute(userId, request);
        log.info(
                "profile.update userId={} displayNameChanged={} reversalModeChanged={} phoneChanged={}"
                        + " avatarCodeChanged={} birthDateChanged={}",
                userId,
                request.displayName() != null,
                request.reversalMode() != null,
                request.phone() != null,
                request.avatarCode() != null,
                request.birthDate() != null);
        return response;
    }
}
