package vn.t3tarot.api.common.security.jwt;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.time.Duration;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.RedisConnectionFailureException;
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;

@Testcontainers
class AccessTokenRevocationStoreTest {

    private static final int REDIS_PORT = 6379;
    private static final Duration TTL = Duration.ofMinutes(15);
    private static final String ERROR_METRIC = "access_token_revocation_redis_error_total";

    @Container
    static final GenericContainer<?> REDIS =
            new GenericContainer<>(DockerImageName.parse("redis:7.4-alpine")).withExposedPorts(REDIS_PORT);

    private static LettuceConnectionFactory connectionFactory;
    private static StringRedisTemplate redisTemplate;

    private final SimpleMeterRegistry meterRegistry = new SimpleMeterRegistry();
    private final AccessTokenRevocationStore store =
            new AccessTokenRevocationStore(redisTemplate, new AccessTokenRevocationProperties(true), meterRegistry);

    @BeforeAll
    static void connect() {
        connectionFactory = new LettuceConnectionFactory(REDIS.getHost(), REDIS.getMappedPort(REDIS_PORT));
        connectionFactory.afterPropertiesSet();
        redisTemplate = new StringRedisTemplate(connectionFactory);
        redisTemplate.afterPropertiesSet();
    }

    @AfterAll
    static void disconnect() {
        connectionFactory.destroy();
    }

    private double errorCount(String operation) {
        return meterRegistry
                .get(ERROR_METRIC)
                .tag("operation", operation)
                .counter()
                .count();
    }

    private static StringRedisTemplate failingTemplate() {
        StringRedisTemplate failingTemplate = mock(StringRedisTemplate.class);
        RedisConnectionFailureException failure = new RedisConnectionFailureException("connection refused");
        when(failingTemplate.opsForValue()).thenThrow(failure);
        when(failingTemplate.hasKey(anyString())).thenThrow(failure);
        return failingTemplate;
    }

    @Test
    void reportsRevokedOnlyForSessionsThatWereRevoked() {
        UUID revoked = UUID.randomUUID();
        UUID untouched = UUID.randomUUID();

        store.revoke(List.of(revoked), TTL);

        assertThat(store.isRevoked(revoked)).isTrue();
        assertThat(store.isRevoked(untouched)).isFalse();
    }

    @Test
    void revokesEverySessionOfTheBatch() {
        UUID first = UUID.randomUUID();
        UUID second = UUID.randomUUID();
        UUID third = UUID.randomUUID();

        store.revoke(List.of(first, second, third), TTL);

        assertThat(store.isRevoked(first)).isTrue();
        assertThat(store.isRevoked(second)).isTrue();
        assertThat(store.isRevoked(third)).isTrue();
    }

    @Test
    void storesUnderSessionKeyWithTimeToLive() {
        UUID sessionId = UUID.randomUUID();

        store.revoke(List.of(sessionId), TTL);

        assertThat(redisTemplate.getExpire("rv:sid:" + sessionId)).isBetween(1L, TTL.toSeconds());
    }

    @Test
    void writesNothingForAnEmptyBatch() {
        UUID sessionId = UUID.randomUUID();

        store.revoke(List.of(), TTL);

        assertThat(store.isRevoked(sessionId)).isFalse();
    }

    @Test
    void ignoresEverythingWhenDisabled() {
        StringRedisTemplate unusedTemplate = mock(StringRedisTemplate.class);
        AccessTokenRevocationStore disabled =
                new AccessTokenRevocationStore(unusedTemplate, new AccessTokenRevocationProperties(false), meterRegistry);
        UUID sessionId = UUID.randomUUID();
        store.revoke(List.of(sessionId), TTL);

        disabled.revoke(List.of(sessionId), TTL);

        assertThat(disabled.isRevoked(sessionId)).isFalse();
        verifyNoInteractions(unusedTemplate);
    }

    @Test
    void treatsSessionAsNotRevokedAndCountsErrorWhenRedisFailsOnCheck() {
        AccessTokenRevocationStore failing = new AccessTokenRevocationStore(
                failingTemplate(), new AccessTokenRevocationProperties(true), meterRegistry);

        boolean isRevoked = failing.isRevoked(UUID.randomUUID());

        assertThat(isRevoked).isFalse();
        assertThat(errorCount("check")).isEqualTo(1.0);
        assertThat(errorCount("write")).isZero();
    }

    @Test
    void swallowsFailureAndCountsErrorWhenRedisFailsOnWrite() {
        AccessTokenRevocationStore failing = new AccessTokenRevocationStore(
                failingTemplate(), new AccessTokenRevocationProperties(true), meterRegistry);

        failing.revoke(List.of(UUID.randomUUID(), UUID.randomUUID()), TTL);

        assertThat(errorCount("write")).isEqualTo(1.0);
        assertThat(errorCount("check")).isZero();
    }
}
