package vn.t3tarot.api.identity.shared.repository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import java.sql.Timestamp;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import vn.t3tarot.api.common.time.VietnamClock;
import vn.t3tarot.api.identity.IdentityIntegrationTest;

class UserIdentityHotPathRepositoryTest extends IdentityIntegrationTest {

    @Autowired
    private UserIdentityHotPathRepository identities;

    @Autowired
    private VietnamClock clock;

    private UUID emailIdentityOf(Account account) {
        return scalar(
                UUID.class,
                "SELECT id FROM user_identity WHERE user_id = ? AND provider = 'EMAIL'",
                userIdOf(account));
    }

    private Instant lastLoginOf(UUID identityId) {
        return jdbcClient.sql("SELECT last_login_at FROM user_identity WHERE id = :id")
                .param("id", identityId)
                .query(Timestamp.class)
                .optional()
                .map(Timestamp::toInstant)
                .orElse(null);
    }

    private void setLastLogin(UUID identityId, Instant value) {
        jdbcClient.sql("UPDATE user_identity SET last_login_at = :value WHERE id = :id")
                .param("value", SqlTimestamps.of(value))
                .param("id", identityId)
                .update();
    }

    @Test
    void recordsFirstLoginImmediately() throws Exception {
        UUID identityId = emailIdentityOf(registerVerifiedAccount());
        Instant now = clock.instant();

        identities.recordLogin(identityId, now);

        assertThat(lastLoginOf(identityId)).isCloseTo(now, within(1, ChronoUnit.MILLIS));
    }

    @Test
    void skipsWriteWhenLastLoginIsMoreRecentThanTheWriteInterval() throws Exception {
        UUID identityId = emailIdentityOf(registerVerifiedAccount());
        Instant now = clock.instant();
        Instant recent = now.minusSeconds(60);
        setLastLogin(identityId, recent);

        identities.recordLogin(identityId, now);

        assertThat(lastLoginOf(identityId)).isCloseTo(recent, within(1, ChronoUnit.MILLIS));
    }

    @Test
    void writesAgainOnceTheWriteIntervalHasPassed() throws Exception {
        UUID identityId = emailIdentityOf(registerVerifiedAccount());
        Instant now = clock.instant();
        setLastLogin(identityId, now.minusSeconds(10 * 60));

        identities.recordLogin(identityId, now);

        assertThat(lastLoginOf(identityId)).isCloseTo(now, within(1, ChronoUnit.MILLIS));
    }
}
