package vn.t3tarot.api.identity.profile.repository;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import vn.t3tarot.api.ApiIntegrationTest;
import vn.t3tarot.api.identity.ProfileFixtures;
import vn.t3tarot.api.identity.profile.entity.FieldAssignment;
import vn.t3tarot.api.identity.profile.entity.Profile;
import vn.t3tarot.api.identity.profile.entity.ProfileChange;
import vn.t3tarot.api.identity.profile.enumeration.ReversalMode;

class ProfileHotPathRepositoryTest extends ApiIntegrationTest {

    private static final Instant NOW = Instant.parse("2026-12-14T05:00:00Z");

    @Autowired
    private ProfileHotPathRepository repository;

    private ProfileFixtures fixtures;

    @BeforeEach
    void provideFixtures() {
        fixtures = new ProfileFixtures(jdbcClient);
    }

    private String storedDisplayName(UUID userId) {
        return jdbcClient.sql("SELECT display_name FROM app_user WHERE id = :id")
                .param("id", userId)
                .query(String.class)
                .optional()
                .orElse(null);
    }

    private String storedReversalMode(UUID userId) {
        return scalar(String.class, "SELECT reversal_mode FROM app_user WHERE id = ?", userId);
    }

    private static ProfileChange nameAndMode(String displayName, ReversalMode reversalMode) {
        return change(
                displayName,
                reversalMode,
                FieldAssignment.unchanged(),
                FieldAssignment.unchanged(),
                FieldAssignment.unchanged());
    }

    private static ProfileChange change(
            String displayName,
            ReversalMode reversalMode,
            FieldAssignment<String> phone,
            FieldAssignment<String> avatarCode,
            FieldAssignment<LocalDate> birthDate) {
        return new ProfileChange(displayName, reversalMode, phone, avatarCode, birthDate);
    }

    private static ProfileChange contact(
            FieldAssignment<String> phone, FieldAssignment<String> avatarCode, FieldAssignment<LocalDate> birthDate) {
        return change(null, null, phone, avatarCode, birthDate);
    }

    private <T> T storedColumn(Class<T> type, String column, UUID userId) {
        return jdbcClient.sql("SELECT " + column + " FROM app_user WHERE id = :id")
                .param("id", userId)
                .query(type)
                .optional()
                .orElse(null);
    }

    private void givenContact(UUID userId, String phone, String avatarCode, LocalDate birthDate) {
        jdbcClient.sql("UPDATE app_user SET phone_e164 = :phone, avatar_code = :avatarCode, birth_date = :birthDate"
                        + " WHERE id = :id")
                .param("phone", phone)
                .param("avatarCode", avatarCode)
                .param("birthDate", birthDate)
                .param("id", userId)
                .update();
    }

    @Test
    void setsThePhoneTheAvatarAndTheBirthDateAndReturnsThem() {
        UUID userId = createUser();

        Profile profile = repository
                .update(
                        userId,
                        contact(
                                FieldAssignment.set("+84900000101"),
                                FieldAssignment.set("AVATAR_03"),
                                FieldAssignment.set(LocalDate.of(1995, 8, 15))),
                        NOW)
                .orElseThrow();

        assertThat(profile.phone()).isEqualTo("+84900000101");
        assertThat(profile.avatarCode()).isEqualTo("AVATAR_03");
        assertThat(profile.birthDate()).isEqualTo(LocalDate.of(1995, 8, 15));
        assertThat(storedColumn(String.class, "phone_e164", userId)).isEqualTo("+84900000101");
        assertThat(storedColumn(String.class, "avatar_code", userId)).isEqualTo("AVATAR_03");
        assertThat(storedColumn(LocalDate.class, "birth_date", userId)).isEqualTo(LocalDate.of(1995, 8, 15));
    }

    @Test
    void keepsTheContactColumnsWhenTheyAreNotProvided() {
        UUID userId = createUser();
        givenContact(userId, "+84900000102", "AVATAR_04", LocalDate.of(1990, 1, 2));

        Profile profile = repository.update(userId, nameAndMode("New name", null), NOW).orElseThrow();

        assertThat(profile.phone()).isEqualTo("+84900000102");
        assertThat(profile.avatarCode()).isEqualTo("AVATAR_04");
        assertThat(profile.birthDate()).isEqualTo(LocalDate.of(1990, 1, 2));
    }

    @Test
    void clearsOnlyTheColumnsMarkedAsCleared() {
        UUID userId = createUser();
        givenContact(userId, "+84900000103", "AVATAR_05", LocalDate.of(1990, 1, 2));

        Profile profile = repository
                .update(
                        userId,
                        contact(FieldAssignment.clear(), FieldAssignment.unchanged(), FieldAssignment.clear()),
                        NOW)
                .orElseThrow();

        assertThat(profile.phone()).isNull();
        assertThat(profile.birthDate()).isNull();
        assertThat(profile.avatarCode()).isEqualTo("AVATAR_05");
        assertThat(storedColumn(String.class, "phone_e164", userId)).isNull();
        assertThat(storedColumn(LocalDate.class, "birth_date", userId)).isNull();
        assertThat(storedColumn(String.class, "avatar_code", userId)).isEqualTo("AVATAR_05");
    }

    @Test
    void clearsAnAvatarThatWasSet() {
        UUID userId = createUser();
        givenContact(userId, null, "AVATAR_06", null);

        repository.update(
                userId, contact(FieldAssignment.unchanged(), FieldAssignment.clear(), FieldAssignment.unchanged()), NOW);

        assertThat(storedColumn(String.class, "avatar_code", userId)).isNull();
    }

    @Test
    void doesNotTouchTheContactColumnsOfAnotherUser() {
        UUID userA = createUser();
        UUID userB = createUser();
        givenContact(userB, "+84900000104", "AVATAR_07", LocalDate.of(1988, 4, 20));

        repository.update(
                userA,
                contact(FieldAssignment.clear(), FieldAssignment.clear(), FieldAssignment.clear()),
                NOW);

        assertThat(storedColumn(String.class, "phone_e164", userB)).isEqualTo("+84900000104");
        assertThat(storedColumn(String.class, "avatar_code", userB)).isEqualTo("AVATAR_07");
        assertThat(storedColumn(LocalDate.class, "birth_date", userB)).isEqualTo(LocalDate.of(1988, 4, 20));
    }

    @Test
    void doesNotWriteTheContactColumnsOfAnAccountThatIsNotActive() {
        UUID locked = createUser("BLOCKED", 7, "LOCKED");

        assertThat(repository.update(
                        locked,
                        contact(
                                FieldAssignment.set("+84900000105"),
                                FieldAssignment.set("AVATAR_08"),
                                FieldAssignment.set(LocalDate.of(2000, 2, 29))),
                        NOW))
                .isEmpty();

        assertThat(storedColumn(String.class, "phone_e164", locked)).isNull();
        assertThat(storedColumn(String.class, "avatar_code", locked)).isNull();
        assertThat(storedColumn(LocalDate.class, "birth_date", locked)).isNull();
    }

    @Test
    void changesBothFieldsAndReturnsTheRowAfterTheChange() {
        UUID userId = createUser("BLOCKED", 21, "ACTIVE");
        fixtures.passwordLogin(userId, "hotpath_tester");
        fixtures.identity(userId, "EMAIL", "mail@example.test", true, "2026-11-01T00:00:00Z");

        Profile profile = repository.update(userId, nameAndMode("New name", ReversalMode.OFF), NOW).orElseThrow();

        assertThat(profile.displayName()).isEqualTo("New name");
        assertThat(profile.reversalMode()).isEqualTo(ReversalMode.OFF);
        assertThat(profile.questionRetentionDays()).isEqualTo(21);
        assertThat(profile.username()).isEqualTo("hotpath_tester");
        assertThat(profile.email()).isEqualTo("mail@example.test");
        assertThat(storedDisplayName(userId)).isEqualTo("New name");
        assertThat(storedReversalMode(userId)).isEqualTo("OFF");
    }

    @Test
    void keepsTheDisplayNameWhenOnlyTheReversalModeChanges() {
        UUID userId = createUser();
        fixtures.displayName(userId, "Kept name");

        Profile profile = repository.update(userId, nameAndMode(null, ReversalMode.OFF), NOW).orElseThrow();

        assertThat(profile.displayName()).isEqualTo("Kept name");
        assertThat(storedDisplayName(userId)).isEqualTo("Kept name");
        assertThat(storedReversalMode(userId)).isEqualTo("OFF");
    }

    @Test
    void keepsTheReversalModeWhenOnlyTheDisplayNameChanges() {
        UUID userId = createUser("OPPOSITE", 7, "ACTIVE");

        Profile profile = repository.update(userId, nameAndMode("New name", null), NOW).orElseThrow();

        assertThat(profile.reversalMode()).isEqualTo(ReversalMode.OPPOSITE);
        assertThat(storedReversalMode(userId)).isEqualTo("OPPOSITE");
        assertThat(storedDisplayName(userId)).isEqualTo("New name");
    }

    @Test
    void storesTheGivenInstantAsTheUpdateTime() {
        UUID userId = createUser();

        repository.update(userId, nameAndMode("New name", null), NOW);

        assertThat(scalar(OffsetDateTime.class, "SELECT updated_at FROM app_user WHERE id = ?", userId).toInstant())
                .isEqualTo(NOW);
    }

    @Test
    void changesNothingForAccountsThatAreNotActive() {
        UUID locked = createUser("BLOCKED", 7, "LOCKED");
        UUID deleted = createUser("BLOCKED", 7, "DELETED");

        assertThat(repository.update(locked, nameAndMode("New name", ReversalMode.OFF), NOW)).isEmpty();
        assertThat(repository.update(deleted, nameAndMode("New name", ReversalMode.OFF), NOW)).isEmpty();
        assertThat(repository.update(UUID.randomUUID(), nameAndMode("New name", null), NOW)).isEmpty();

        assertThat(storedDisplayName(locked)).isNull();
        assertThat(storedReversalMode(locked)).isEqualTo("BLOCKED");
        assertThat(storedDisplayName(deleted)).isNull();
    }

    @Test
    void changesOnlyTheRowOfTheGivenUser() {
        UUID userA = createUser();
        UUID userB = createUser();
        fixtures.displayName(userB, "Name of B");

        repository.update(userA, nameAndMode("Name of A", ReversalMode.OFF), NOW);

        assertThat(storedDisplayName(userB)).isEqualTo("Name of B");
        assertThat(storedReversalMode(userB)).isEqualTo("BLOCKED");
    }
}
