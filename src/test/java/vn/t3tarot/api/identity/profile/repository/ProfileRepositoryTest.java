package vn.t3tarot.api.identity.profile.repository;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import vn.t3tarot.api.ApiIntegrationTest;
import vn.t3tarot.api.identity.ProfileFixtures;
import vn.t3tarot.api.identity.profile.entity.Profile;
import vn.t3tarot.api.identity.profile.enumeration.ReversalMode;

class ProfileRepositoryTest extends ApiIntegrationTest {

    private static final String EARLY = "2026-11-01T00:00:00Z";
    private static final String LATE = "2026-11-02T00:00:00Z";

    @Autowired
    private ProfileRepository repository;

    private ProfileFixtures fixtures;

    @BeforeEach
    void provideFixtures() {
        fixtures = new ProfileFixtures(jdbcClient);
    }

    @Test
    void readsTheSettingsOfAnAccountWithoutLoginOrEmail() {
        UUID userId = createUser("OFF", 14, "ACTIVE");

        Profile profile = repository.findActive(userId).orElseThrow();

        assertThat(profile.userId()).isEqualTo(userId);
        assertThat(profile.username()).isNull();
        assertThat(profile.displayName()).isNull();
        assertThat(profile.email()).isNull();
        assertThat(profile.reversalMode()).isEqualTo(ReversalMode.OFF);
        assertThat(profile.questionRetentionDays()).isEqualTo(14);
        assertThat(profile.createdAt()).isNotNull();
    }

    @Test
    void readsTheUsernameWithItsOriginalCase() {
        UUID userId = createUser();
        fixtures.passwordLogin(userId, "Repo_Tester");

        assertThat(repository.findActive(userId).orElseThrow().username()).isEqualTo("Repo_Tester");
    }

    @Test
    void prefersTheVerifiedEmailIdentityOverGoogle() {
        UUID userId = createUser();
        fixtures.identity(userId, "GOOGLE", "google@example.test", true, EARLY);
        fixtures.identity(userId, "EMAIL", "mail@example.test", true, LATE);

        assertThat(repository.findActive(userId).orElseThrow().email()).isEqualTo("mail@example.test");
    }

    @Test
    void fallsBackToGoogleWhenTheEmailIdentityIsNotVerified() {
        UUID userId = createUser();
        fixtures.identity(userId, "EMAIL", "mail@example.test", false, EARLY);
        fixtures.identity(userId, "GOOGLE", "google@example.test", true, LATE);

        assertThat(repository.findActive(userId).orElseThrow().email()).isEqualTo("google@example.test");
    }

    @Test
    void returnsNoEmailWhenNothingIsVerified() {
        UUID userId = createUser();
        fixtures.identity(userId, "EMAIL", "mail@example.test", false, EARLY);
        fixtures.identity(userId, "GOOGLE", "google@example.test", false, LATE);

        assertThat(repository.findActive(userId).orElseThrow().email()).isNull();
    }

    @Test
    void neverMixesInTheIdentityOfAnotherUser() {
        UUID userA = createUser();
        UUID userB = createUser();
        fixtures.passwordLogin(userB, "repo_other_user");
        fixtures.identity(userB, "EMAIL", "other@example.test", true, EARLY);

        Profile profile = repository.findActive(userA).orElseThrow();

        assertThat(profile.username()).isNull();
        assertThat(profile.email()).isNull();
    }

    @Test
    void readsTheContactColumnsAsNullForAnOldAccount() {
        UUID userId = createUser();

        Profile profile = repository.findActive(userId).orElseThrow();

        assertThat(profile.phone()).isNull();
        assertThat(profile.avatarCode()).isNull();
        assertThat(profile.birthDate()).isNull();
    }

    @Test
    void readsThePhoneTheAvatarCodeAndTheBirthDate() {
        UUID userId = createUser();
        jdbcClient.sql("UPDATE app_user SET phone_e164 = '+84900000201', avatar_code = 'AVATAR_09',"
                        + " birth_date = DATE '2000-02-29' WHERE id = :id")
                .param("id", userId)
                .update();

        Profile profile = repository.findActive(userId).orElseThrow();

        assertThat(profile.phone()).isEqualTo("+84900000201");
        assertThat(profile.avatarCode()).isEqualTo("AVATAR_09");
        assertThat(profile.birthDate()).isEqualTo(LocalDate.of(2000, 2, 29));
    }

    @Test
    void readsTheSelectedAvatarOfAnActiveAccountAndNullWhenNoneIsPicked() {
        UUID picked = createUser();
        UUID notPicked = createUser();
        jdbcClient.sql("UPDATE app_user SET avatar_code = 'AVATAR_10' WHERE id = :id")
                .param("id", picked)
                .update();

        assertThat(repository.findActiveAvatarSelection(picked).orElseThrow().selectedCode()).isEqualTo("AVATAR_10");
        assertThat(repository.findActiveAvatarSelection(notPicked).orElseThrow().selectedCode()).isNull();
    }

    @Test
    void returnsNoAvatarSelectionForAccountsThatAreNotActiveOrUnknown() {
        assertThat(repository.findActiveAvatarSelection(createUser("BLOCKED", 7, "LOCKED"))).isEmpty();
        assertThat(repository.findActiveAvatarSelection(createUser("BLOCKED", 7, "DELETED"))).isEmpty();
        assertThat(repository.findActiveAvatarSelection(UUID.randomUUID())).isEmpty();
    }

    @Test
    void returnsNothingForAccountsThatAreNotActiveOrUnknown() {
        assertThat(repository.findActive(createUser("BLOCKED", 7, "LOCKED"))).isEqualTo(Optional.empty());
        assertThat(repository.findActive(createUser("BLOCKED", 7, "DELETED"))).isEqualTo(Optional.empty());
        assertThat(repository.findActive(UUID.randomUUID())).isEqualTo(Optional.empty());
    }
}
