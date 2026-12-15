package vn.t3tarot.api.identity.profile.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import vn.t3tarot.api.common.constant.CommonErrorCode;
import vn.t3tarot.api.common.error.ApiException;
import vn.t3tarot.api.identity.profile.dto.response.ProfileResponse;
import vn.t3tarot.api.identity.profile.entity.Profile;
import vn.t3tarot.api.identity.profile.enumeration.ReversalMode;
import vn.t3tarot.api.identity.profile.enumeration.ZodiacSign;
import vn.t3tarot.api.identity.profile.repository.ProfileRepository;
import vn.t3tarot.api.reading.ReadingApi;

class ViewProfileTest {

    private static final UUID USER_A = UUID.fromString("3f2a9c1e-7b4d-4e8a-9c2f-1a2b3c4d5e6f");
    private static final Instant CREATED_AT = Instant.parse("2026-11-21T05:00:00Z");

    private final ProfileRepository profiles = mock(ProfileRepository.class);
    private final ReadingApi readingApi = mock(ReadingApi.class);
    private final ViewProfile viewProfile = new ViewProfile(profiles, readingApi);

    @Test
    void combinesTheStoredProfileWithTheReadingCount() {
        when(profiles.findActive(USER_A))
                .thenReturn(Optional.of(new Profile(
                        USER_A, "tarot_tester", "Placeholder name", "someone@example.test", ReversalMode.OFF, 7,
                        CREATED_AT, "+84900000000", "AVATAR_01", LocalDate.of(1995, 8, 15))));
        when(readingApi.countReadings(USER_A)).thenReturn(12L);

        ProfileResponse response = viewProfile.execute(USER_A);

        assertThat(response.userId()).isEqualTo(USER_A);
        assertThat(response.username()).isEqualTo("tarot_tester");
        assertThat(response.displayName()).isEqualTo("Placeholder name");
        assertThat(response.email()).isEqualTo("someone@example.test");
        assertThat(response.reversalMode()).isEqualTo(ReversalMode.OFF);
        assertThat(response.questionRetentionDays()).isEqualTo(7);
        assertThat(response.readingCount()).isEqualTo(12);
        assertThat(response.createdAt()).isEqualTo(CREATED_AT);
        assertThat(response.phone()).isEqualTo("+84900000000");
        assertThat(response.avatarCode()).isEqualTo("AVATAR_01");
        assertThat(response.birthDate()).isEqualTo(LocalDate.of(1995, 8, 15));
        assertThat(response.zodiacSign()).isEqualTo(ZodiacSign.LEO);
    }

    @Test
    void leavesTheZodiacSignNullWhenThereIsNoBirthDate() {
        when(profiles.findActive(USER_A))
                .thenReturn(Optional.of(new Profile(
                        USER_A, null, null, null, ReversalMode.BLOCKED, 7, CREATED_AT, null, null, null)));

        ProfileResponse response = viewProfile.execute(USER_A);

        assertThat(response.phone()).isNull();
        assertThat(response.avatarCode()).isNull();
        assertThat(response.birthDate()).isNull();
        assertThat(response.zodiacSign()).isNull();
    }

    @Test
    void doesNotPrintPersonalDataInToString() {
        when(profiles.findActive(USER_A))
                .thenReturn(Optional.of(new Profile(
                        USER_A, null, "Secret name", null, ReversalMode.OFF, 7, CREATED_AT,
                        "+84911111111", "AVATAR_01", LocalDate.of(1995, 8, 15))));

        Profile profile = profiles.findActive(USER_A).orElseThrow();
        ProfileResponse response = viewProfile.execute(USER_A);

        assertThat(profile.toString()).doesNotContain("+84911111111").doesNotContain("1995").doesNotContain("Secret");
        assertThat(response.toString()).doesNotContain("+84911111111").doesNotContain("1995").doesNotContain("Secret");
    }

    @Test
    void refusesAnAccountThatIsNotActiveWithoutCountingReadings() {
        when(profiles.findActive(USER_A)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> viewProfile.execute(USER_A))
                .isInstanceOfSatisfying(ApiException.class, ex -> assertThat(ex.getErrorCode())
                        .isEqualTo(CommonErrorCode.FORBIDDEN));
        verifyNoInteractions(readingApi);
    }
}
