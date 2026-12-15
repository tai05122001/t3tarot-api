package vn.t3tarot.api.identity.profile.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import vn.t3tarot.api.common.constant.CommonErrorCode;
import vn.t3tarot.api.common.error.ApiException;
import vn.t3tarot.api.identity.profile.dto.request.UpdateProfileRequest;
import vn.t3tarot.api.identity.profile.dto.response.AvatarListResponse;
import vn.t3tarot.api.identity.profile.dto.response.ProfileResponse;
import vn.t3tarot.api.identity.profile.enumeration.ReversalMode;

class ProfileFacadeTest {

    private static final UUID USER_A = UUID.fromString("3f2a9c1e-7b4d-4e8a-9c2f-1a2b3c4d5e6f");

    private final ViewProfile viewProfile = mock(ViewProfile.class);
    private final UpdateProfile updateProfile = mock(UpdateProfile.class);
    private final ListAvatars listAvatars = mock(ListAvatars.class);
    private final ProfileFacade facade = new ProfileFacade(viewProfile, updateProfile, listAvatars);

    @Test
    void returnsTheProfileTheUseCaseBuilt() {
        ProfileResponse profile = mock(ProfileResponse.class);
        when(viewProfile.execute(USER_A)).thenReturn(profile);

        assertThat(facade.view(USER_A)).isSameAs(profile);
    }

    @Test
    void returnsTheProfileAfterTheUpdate() {
        UpdateProfileRequest request = new UpdateProfileRequest("name", ReversalMode.OFF, null, null, null);
        ProfileResponse profile = mock(ProfileResponse.class);
        when(updateProfile.execute(USER_A, request)).thenReturn(profile);

        assertThat(facade.update(USER_A, request)).isSameAs(profile);
    }

    @Test
    void returnsTheAvatarListTheUseCaseBuilt() {
        AvatarListResponse avatars = new AvatarListResponse(List.of("AVATAR_01"), null);
        when(listAvatars.execute(USER_A)).thenReturn(avatars);

        assertThat(facade.listAvatars(USER_A)).isSameAs(avatars);
    }

    @Test
    void letsBusinessErrorsReachTheCaller() {
        UpdateProfileRequest request = new UpdateProfileRequest("name", null, null, null, null);
        when(viewProfile.execute(USER_A)).thenThrow(new ApiException(CommonErrorCode.FORBIDDEN));
        when(updateProfile.execute(USER_A, request)).thenThrow(new ApiException(CommonErrorCode.FORBIDDEN));

        assertThatThrownBy(() -> facade.view(USER_A)).isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> facade.update(USER_A, request)).isInstanceOf(ApiException.class);
    }
}
