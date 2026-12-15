package vn.t3tarot.api.identity.shared.repository;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import vn.t3tarot.api.common.time.VietnamClock;
import vn.t3tarot.api.identity.IdentityIntegrationTest;

class PasswordCredentialHotPathRepositoryTest extends IdentityIntegrationTest {

    private static final int MAX_FAILED_LOGINS = 5;
    private static final Duration LOCKOUT = Duration.ofMinutes(15);

    @Autowired
    private PasswordCredentialHotPathRepository credentials;

    @Autowired
    private VietnamClock clock;

    private int failedCountOf(UUID userId) {
        return scalar(Integer.class, "SELECT failed_login_count FROM password_credential WHERE user_id = ?", userId);
    }

    private boolean isLockedColumnSet(UUID userId) {
        return scalar(Boolean.class, "SELECT locked_until IS NOT NULL FROM password_credential WHERE user_id = ?", userId);
    }

    private void setState(UUID userId, int failedCount, Instant lockedUntil) {
        jdbcClient.sql("UPDATE password_credential SET failed_login_count = :count, locked_until = :until WHERE user_id = :id")
                .param("count", failedCount)
                .param("until", lockedUntil == null ? null : SqlTimestamps.of(lockedUntil))
                .param("id", userId)
                .update();
    }

    @Nested
    class RecordFailure {

        @Test
        void locksOnFifthConsecutiveFailure() throws Exception {
            UUID userId = userIdOf(registerVerifiedAccount());
            Instant now = clock.instant();
            setState(userId, MAX_FAILED_LOGINS - 1, null);

            credentials.recordFailure(userId, MAX_FAILED_LOGINS, now.plus(LOCKOUT), now);

            assertThat(failedCountOf(userId)).isEqualTo(MAX_FAILED_LOGINS);
            assertThat(isLockedColumnSet(userId)).isTrue();
        }

        @Test
        void restartsCountAtOneWhenLockHasExpired() throws Exception {
            UUID userId = userIdOf(registerVerifiedAccount());
            Instant now = clock.instant();
            setState(userId, MAX_FAILED_LOGINS, now.minusSeconds(1));

            credentials.recordFailure(userId, MAX_FAILED_LOGINS, now.plus(LOCKOUT), now);

            assertThat(failedCountOf(userId)).isEqualTo(1);
            assertThat(isLockedColumnSet(userId)).isFalse();
        }

        @Test
        void locksAgainOnlyAfterFullNewRoundOfFailuresOnceLockHasExpired() throws Exception {
            UUID userId = userIdOf(registerVerifiedAccount());
            Instant now = clock.instant();
            setState(userId, MAX_FAILED_LOGINS, now.minusSeconds(1));

            for (int attempt = 1; attempt < MAX_FAILED_LOGINS; attempt++) {
                credentials.recordFailure(userId, MAX_FAILED_LOGINS, now.plus(LOCKOUT), now);
                assertThat(isLockedColumnSet(userId)).as("attempt %d", attempt).isFalse();
            }
            credentials.recordFailure(userId, MAX_FAILED_LOGINS, now.plus(LOCKOUT), now);

            assertThat(failedCountOf(userId)).isEqualTo(MAX_FAILED_LOGINS);
            assertThat(isLockedColumnSet(userId)).isTrue();
        }

        @Test
        void locksImmediatelyWhenLimitIsOneAndLockHasExpired() throws Exception {
            UUID userId = userIdOf(registerVerifiedAccount());
            Instant now = clock.instant();
            setState(userId, 1, now.minusSeconds(1));

            credentials.recordFailure(userId, 1, now.plus(LOCKOUT), now);

            assertThat(failedCountOf(userId)).isEqualTo(1);
            assertThat(isLockedColumnSet(userId)).isTrue();
        }
    }

    @Nested
    class RecordSuccess {

        @Test
        void acceptsCleanCredential() throws Exception {
            UUID userId = userIdOf(registerVerifiedAccount());

            assertThat(credentials.recordSuccess(userId, clock.instant())).isTrue();
            assertThat(failedCountOf(userId)).isZero();
        }

        @Test
        void clearsCounterWhenLockHasExpired() throws Exception {
            UUID userId = userIdOf(registerVerifiedAccount());
            Instant now = clock.instant();
            setState(userId, MAX_FAILED_LOGINS, now.minusSeconds(60));

            assertThat(credentials.recordSuccess(userId, now)).isTrue();
            assertThat(failedCountOf(userId)).isZero();
            assertThat(isLockedColumnSet(userId)).isFalse();
        }

        @Test
        void refusesAndKeepsActiveLock() throws Exception {
            UUID userId = userIdOf(registerVerifiedAccount());
            Instant now = clock.instant();
            setState(userId, MAX_FAILED_LOGINS, now.plus(LOCKOUT));

            assertThat(credentials.recordSuccess(userId, now)).isFalse();
            assertThat(failedCountOf(userId)).isEqualTo(MAX_FAILED_LOGINS);
            assertThat(isLockedColumnSet(userId)).isTrue();
        }

        @Test
        void refusesUnknownUser() {
            assertThat(credentials.recordSuccess(UUID.randomUUID(), clock.instant())).isFalse();
        }
    }

    @Nested
    class WhenFailureRacesWithSuccess {

        private static final int ROUNDS = 40;

        @Test
        void neverLeavesFifthFailureUnrecorded() throws Exception {
            UUID userId = userIdOf(registerVerifiedAccount());
            ExecutorService pool = Executors.newFixedThreadPool(2);
            try {
                for (int round = 0; round < ROUNDS; round++) {
                    Instant now = clock.instant();
                    setState(userId, MAX_FAILED_LOGINS - 1, null);
                    CountDownLatch start = new CountDownLatch(1);
                    List<Future<?>> calls = new ArrayList<>();
                    calls.add(pool.submit(() -> {
                        start.await();
                        credentials.recordFailure(userId, MAX_FAILED_LOGINS, now.plus(LOCKOUT), now);
                        return null;
                    }));
                    calls.add(pool.submit(() -> {
                        start.await();
                        return credentials.recordSuccess(userId, now);
                    }));
                    start.countDown();
                    for (Future<?> call : calls) {
                        call.get();
                    }

                    int count = failedCountOf(userId);
                    boolean isLocked = isLockedColumnSet(userId);
                    assertThat(isLocked ? count == MAX_FAILED_LOGINS : count == 1)
                            .as("round %d: count=%d locked=%s", round, count, isLocked)
                            .isTrue();
                }
            } finally {
                pool.shutdownNow();
            }
        }

        @Test
        void refusesEveryParallelSuccessWhileLockIsActive() throws Exception {
            UUID userId = userIdOf(registerVerifiedAccount());
            Instant now = clock.instant();
            setState(userId, MAX_FAILED_LOGINS, now.plus(LOCKOUT));
            int threads = 6;
            ExecutorService pool = Executors.newFixedThreadPool(threads);
            try {
                CountDownLatch start = new CountDownLatch(1);
                List<Future<Boolean>> results = new ArrayList<>();
                for (int index = 0; index < threads; index++) {
                    results.add(pool.submit(() -> {
                        start.await();
                        return credentials.recordSuccess(userId, now);
                    }));
                }
                start.countDown();
                for (Future<Boolean> result : results) {
                    assertThat(result.get()).isFalse();
                }
            } finally {
                pool.shutdownNow();
            }

            assertThat(isLockedColumnSet(userId)).isTrue();
            assertThat(failedCountOf(userId)).isEqualTo(MAX_FAILED_LOGINS);
        }
    }
}
