package vn.t3tarot.api.identity.profile.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import vn.t3tarot.api.common.constant.CommonErrorCode;
import vn.t3tarot.api.common.constant.ErrorCode;
import vn.t3tarot.api.common.constant.ViolationCodes;
import vn.t3tarot.api.common.error.ApiException;
import vn.t3tarot.api.common.error.FieldViolation;
import vn.t3tarot.api.common.error.InvalidParamException;
import vn.t3tarot.api.common.time.VietnamClock;
import vn.t3tarot.api.identity.profile.config.ProfileProperties;
import vn.t3tarot.api.identity.profile.dto.request.UpdateProfileRequest;
import vn.t3tarot.api.identity.profile.dto.response.ProfileResponse;
import vn.t3tarot.api.identity.profile.entity.FieldAssignment;
import vn.t3tarot.api.identity.profile.entity.Profile;
import vn.t3tarot.api.identity.profile.entity.ProfileChange;
import vn.t3tarot.api.identity.profile.enumeration.ReversalMode;
import vn.t3tarot.api.identity.profile.enumeration.ZodiacSign;
import vn.t3tarot.api.identity.profile.repository.ProfileHotPathRepository;
import vn.t3tarot.api.identity.shared.enumeration.IdentityErrorCode;
import vn.t3tarot.api.reading.ReadingApi;

class UpdateProfileTest {

    private static final UUID USER_A = UUID.fromString("3f2a9c1e-7b4d-4e8a-9c2f-1a2b3c4d5e6f");
    private static final Instant NOW = Instant.parse("2026-12-14T05:00:00Z");
    private static final Instant JUST_AFTER_VIETNAM_MIDNIGHT = Instant.parse("2026-12-14T17:30:00Z");

    private final ProfileHotPathRepository profiles = mock(ProfileHotPathRepository.class);
    private final ReadingApi readingApi = mock(ReadingApi.class);
    private final ProfileProperties properties = new ProfileProperties(Set.of("AVATAR_01", "AVATAR_02"));
    private final UpdateProfile updateProfile = useCaseAt(NOW);

    private UpdateProfile useCaseAt(Instant instant) {
        return new UpdateProfile(
                new VietnamClock(Clock.fixed(instant, ZoneOffset.UTC)), properties, profiles, readingApi);
    }

    private static Profile profile(String displayName, ReversalMode reversalMode) {
        return new Profile(USER_A, null, displayName, null, reversalMode, 7, NOW, null, null, null);
    }

    private static ProfileChange nameAndMode(String displayName, ReversalMode reversalMode) {
        return new ProfileChange(
                displayName,
                reversalMode,
                FieldAssignment.unchanged(),
                FieldAssignment.unchanged(),
                FieldAssignment.unchanged());
    }

    private static UpdateProfileRequest contact(String phone, String avatarCode, String birthDate) {
        return new UpdateProfileRequest(null, null, phone, avatarCode, birthDate);
    }

    private ProfileChange writtenChange() {
        ArgumentCaptor<ProfileChange> captor = ArgumentCaptor.forClass(ProfileChange.class);
        verify(profiles).update(eq(USER_A), captor.capture(), eq(NOW));
        return captor.getValue();
    }

    private static ErrorCode errorCodeOf(Throwable throwable) {
        return ((ApiException) throwable).getErrorCode();
    }

    private static List<FieldViolation> violationsOf(Throwable throwable) {
        return ((InvalidParamException) throwable).getViolations();
    }

    @Test
    void writesTheGivenFieldsAndAnswersWithTheStoredProfileAndReadingCount() {
        when(profiles.update(USER_A, nameAndMode("New name", ReversalMode.OFF), NOW))
                .thenReturn(Optional.of(profile("New name", ReversalMode.OFF)));
        when(readingApi.countReadings(USER_A)).thenReturn(3L);

        ProfileResponse response =
                updateProfile.execute(USER_A, new UpdateProfileRequest(" New name ", ReversalMode.OFF, null, null, null));

        assertThat(response.displayName()).isEqualTo("New name");
        assertThat(response.reversalMode()).isEqualTo(ReversalMode.OFF);
        assertThat(response.readingCount()).isEqualTo(3);
    }

    @Test
    void passesAnAbsentFieldAsNullSoTheStoredValueIsKept() {
        when(profiles.update(USER_A, nameAndMode(null, ReversalMode.BLOCKED), NOW))
                .thenReturn(Optional.of(profile("Kept", ReversalMode.BLOCKED)));

        updateProfile.execute(USER_A, new UpdateProfileRequest(null, ReversalMode.BLOCKED, null, null, null));

        verify(profiles).update(USER_A, nameAndMode(null, ReversalMode.BLOCKED), NOW);
    }

    @Test
    void rejectsARequestWithoutAnyFieldBeforeTouchingTheDatabase() {
        assertThatThrownBy(() -> updateProfile.execute(USER_A, new UpdateProfileRequest(null, null, null, null, null)))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> assertThat(errorCodeOf(ex)).isEqualTo(CommonErrorCode.INVALID_PARAM));
        verifyNoInteractions(profiles, readingApi);
    }

    @Test
    void rejectsTheOppositeReversalModeBeforeTouchingTheDatabase() {
        assertThatThrownBy(() -> updateProfile.execute(
                        USER_A, new UpdateProfileRequest("name", ReversalMode.OPPOSITE, null, null, null)))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> assertThat(errorCodeOf(ex))
                        .isEqualTo(IdentityErrorCode.PROFILE_REVERSAL_MODE_UNSUPPORTED));
        verifyNoInteractions(profiles, readingApi);
    }

    @Test
    void refusesAnAccountThatIsNotActive() {
        when(profiles.update(USER_A, nameAndMode("name", null), NOW)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> updateProfile.execute(USER_A, new UpdateProfileRequest("name", null, null, null, null)))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> assertThat(errorCodeOf(ex)).isEqualTo(CommonErrorCode.FORBIDDEN));
        verifyNoInteractions(readingApi);
    }

    @Test
    void leavesTheNewFieldsUnchangedWhenTheyAreAbsent() {
        when(profiles.update(any(), any(), any())).thenReturn(Optional.of(profile("name", ReversalMode.OFF)));

        updateProfile.execute(USER_A, new UpdateProfileRequest("name", null, null, null, null));

        ProfileChange change = writtenChange();
        assertThat(change.phone()).isEqualTo(FieldAssignment.unchanged());
        assertThat(change.avatarCode()).isEqualTo(FieldAssignment.unchanged());
        assertThat(change.birthDate()).isEqualTo(FieldAssignment.unchanged());
    }

    @Test
    void setsTheNormalizedPhoneTheAllowedAvatarAndTheParsedBirthDate() {
        when(profiles.update(any(), any(), any())).thenReturn(Optional.of(profile("name", ReversalMode.OFF)));

        updateProfile.execute(USER_A, contact("0900 000.000", "AVATAR_02", "1995-08-15"));

        ProfileChange change = writtenChange();
        assertThat(change.phone()).isEqualTo(FieldAssignment.set("+84900000000"));
        assertThat(change.avatarCode()).isEqualTo(FieldAssignment.set("AVATAR_02"));
        assertThat(change.birthDate()).isEqualTo(FieldAssignment.set(LocalDate.of(1995, 8, 15)));
    }

    @Test
    void anEmptyStringClearsEachNewFieldAndCountsAsAChange() {
        when(profiles.update(any(), any(), any())).thenReturn(Optional.of(profile(null, ReversalMode.OFF)));

        updateProfile.execute(USER_A, contact("", "", ""));

        ProfileChange change = writtenChange();
        assertThat(change.phone()).isEqualTo(FieldAssignment.clear());
        assertThat(change.avatarCode()).isEqualTo(FieldAssignment.clear());
        assertThat(change.birthDate()).isEqualTo(FieldAssignment.clear());
    }

    @Test
    void answersWithTheZodiacSignOfTheStoredBirthDate() {
        Profile stored = new Profile(
                USER_A, null, null, null, ReversalMode.OFF, 7, NOW, "+84900000000", "AVATAR_01", LocalDate.of(1995, 8, 15));
        when(profiles.update(any(), any(), any())).thenReturn(Optional.of(stored));

        ProfileResponse response = updateProfile.execute(USER_A, contact(null, null, "1995-08-15"));

        assertThat(response.phone()).isEqualTo("+84900000000");
        assertThat(response.avatarCode()).isEqualTo("AVATAR_01");
        assertThat(response.birthDate()).isEqualTo(LocalDate.of(1995, 8, 15));
        assertThat(response.zodiacSign()).isEqualTo(ZodiacSign.LEO);
    }

    @ParameterizedTest
    @ValueSource(strings = {"12345", "+0123456789", "+84a912345678", "09123456789", "   ", "+1234567", "+1234567890123456"})
    void rejectsAPhoneThatIsNotAVietnameseNumberOrE164(String phone) {
        assertThatThrownBy(() -> updateProfile.execute(USER_A, contact(phone, null, null)))
                .isInstanceOf(InvalidParamException.class)
                .satisfies(ex -> assertThat(violationsOf(ex))
                        .containsExactly(new FieldViolation("phone", ViolationCodes.INVALID_FORMAT)));
        verifyNoInteractions(profiles, readingApi);
    }

    @ParameterizedTest
    @ValueSource(strings = {"AVATAR_99", "avatar_01", "AVATAR_01 ", " AVATAR_01"})
    void rejectsAnAvatarCodeOutsideTheAllowedList(String avatarCode) {
        assertThatThrownBy(() -> updateProfile.execute(USER_A, contact(null, avatarCode, null)))
                .isInstanceOf(InvalidParamException.class)
                .satisfies(ex -> assertThat(violationsOf(ex))
                        .containsExactly(new FieldViolation("avatarCode", ViolationCodes.IS_INVALID)));
        verifyNoInteractions(profiles, readingApi);
    }

    @ParameterizedTest
    @ValueSource(strings = {"15/08/1995", "1995-8-5", "1995-02-30", "19950815", "1995-08-15T00:00:00", "+12026-01-01", " 1995-08-15"})
    void rejectsABirthDateThatIsNotIsoLocalDate(String birthDate) {
        assertThatThrownBy(() -> updateProfile.execute(USER_A, contact(null, null, birthDate)))
                .isInstanceOf(InvalidParamException.class)
                .satisfies(ex -> assertThat(violationsOf(ex))
                        .containsExactly(new FieldViolation("birthDate", ViolationCodes.INVALID_FORMAT)));
        verifyNoInteractions(profiles, readingApi);
    }

    @ParameterizedTest
    @ValueSource(strings = {"1899-12-31", "2026-12-15", "9999-12-31"})
    void rejectsABirthDateBefore1900OrAfterTodayInVietnam(String birthDate) {
        assertThatThrownBy(() -> updateProfile.execute(USER_A, contact(null, null, birthDate)))
                .isInstanceOf(InvalidParamException.class)
                .satisfies(ex -> assertThat(violationsOf(ex))
                        .containsExactly(new FieldViolation("birthDate", ViolationCodes.OUT_OF_RANGE)));
        verifyNoInteractions(profiles, readingApi);
    }

    @ParameterizedTest
    @ValueSource(strings = {"1900-01-01", "2026-12-14"})
    void acceptsTheFirstAndTheLastAllowedBirthDate(String birthDate) {
        when(profiles.update(any(), any(), any())).thenReturn(Optional.of(profile(null, ReversalMode.OFF)));

        updateProfile.execute(USER_A, contact(null, null, birthDate));

        assertThat(writtenChange().birthDate()).isEqualTo(FieldAssignment.set(LocalDate.parse(birthDate)));
    }

    @Test
    void measuresTodayInVietnamAndNotInUtc() {
        UpdateProfile afterVietnamMidnight = useCaseAt(JUST_AFTER_VIETNAM_MIDNIGHT);
        when(profiles.update(any(), any(), any())).thenReturn(Optional.of(profile(null, ReversalMode.OFF)));

        afterVietnamMidnight.execute(USER_A, contact(null, null, "2026-12-15"));

        verify(profiles).update(eq(USER_A), any(ProfileChange.class), eq(JUST_AFTER_VIETNAM_MIDNIGHT));
    }

    @Test
    void reportsEveryInvalidFieldTogether() {
        assertThatThrownBy(() -> updateProfile.execute(USER_A, contact("abc", "AVATAR_99", "2026-12-15")))
                .isInstanceOf(InvalidParamException.class)
                .satisfies(ex -> assertThat(violationsOf(ex))
                        .containsExactly(
                                new FieldViolation("phone", ViolationCodes.INVALID_FORMAT),
                                new FieldViolation("avatarCode", ViolationCodes.IS_INVALID),
                                new FieldViolation("birthDate", ViolationCodes.OUT_OF_RANGE)))
                .satisfies(ex -> assertThat(errorCodeOf(ex)).isEqualTo(CommonErrorCode.INVALID_PARAM));
        verifyNoInteractions(profiles, readingApi);
    }

    @Test
    void doesNotEchoTheRejectedValuesInTheExceptionMessage() {
        assertThatThrownBy(() -> updateProfile.execute(USER_A, contact("0900-bad-phone", null, "bad-birth-date")))
                .isInstanceOf(InvalidParamException.class)
                .satisfies(ex -> assertThat(ex.getMessage()).doesNotContain("bad-phone").doesNotContain("bad-birth-date"));
    }
}
