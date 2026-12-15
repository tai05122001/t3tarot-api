package vn.t3tarot.api.identity.profile.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import vn.t3tarot.api.common.constant.CommonErrorCode;
import vn.t3tarot.api.common.error.ApiException;
import vn.t3tarot.api.identity.profile.config.ProfileProperties;
import vn.t3tarot.api.identity.profile.dto.response.AvatarListResponse;
import vn.t3tarot.api.identity.profile.entity.AvatarSelection;
import vn.t3tarot.api.identity.profile.repository.ProfileRepository;

class ListAvatarsTest {

    private static final UUID USER_A = UUID.fromString("3f2a9c1e-7b4d-4e8a-9c2f-1a2b3c4d5e6f");

    private final ProfileRepository profiles = mock(ProfileRepository.class);
    private final ProfileProperties properties =
            new ProfileProperties(new LinkedHashSet<>(List.of("AVATAR_03", "AVATAR_01", "AVATAR_02")));
    private final ListAvatars listAvatars = new ListAvatars(properties, profiles);

    @Test
    void returnsTheCodesInTheConfiguredOrderAndTheSelectedOne() {
        when(profiles.findActiveAvatarSelection(USER_A)).thenReturn(Optional.of(new AvatarSelection("AVATAR_01")));

        AvatarListResponse response = listAvatars.execute(USER_A);

        assertThat(response.avatarCodes()).containsExactly("AVATAR_03", "AVATAR_01", "AVATAR_02");
        assertThat(response.selectedCode()).isEqualTo("AVATAR_01");
    }

    @Test
    void returnsNullSelectedCodeWhenNothingIsPicked() {
        when(profiles.findActiveAvatarSelection(USER_A)).thenReturn(Optional.of(new AvatarSelection(null)));

        assertThat(listAvatars.execute(USER_A).selectedCode()).isNull();
    }

    @Test
    void refusesAnAccountThatIsNotActive() {
        when(profiles.findActiveAvatarSelection(USER_A)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> listAvatars.execute(USER_A))
                .isInstanceOfSatisfying(ApiException.class, ex -> assertThat(ex.getErrorCode())
                        .isEqualTo(CommonErrorCode.FORBIDDEN));
    }

    @Test
    void doesNotPrintTheSelectedCode() {
        assertThat(new AvatarSelection("AVATAR_77").toString()).doesNotContain("AVATAR_77");
    }
}
