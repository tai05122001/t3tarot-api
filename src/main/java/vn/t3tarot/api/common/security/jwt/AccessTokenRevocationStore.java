package vn.t3tarot.api.common.security.jwt;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import java.time.Duration;
import java.util.Collection;
import java.util.UUID;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

@Slf4j
@Component
public class AccessTokenRevocationStore {

    private static final String KEY_PREFIX = "rv:sid:";
    private static final String REVOKED_MARKER = "1";
    private static final String ERROR_METRIC = "access_token_revocation_redis_error_total";
    private static final String OPERATION_TAG = "operation";
    private static final String CHECK_OPERATION = "check";
    private static final String WRITE_OPERATION = "write";

    private final StringRedisTemplate redisTemplate;
    private final AccessTokenRevocationProperties properties;
    private final Counter checkErrorCounter;
    private final Counter writeErrorCounter;

    public AccessTokenRevocationStore(
            StringRedisTemplate redisTemplate,
            AccessTokenRevocationProperties properties,
            MeterRegistry meterRegistry) {
        this.redisTemplate = redisTemplate;
        this.properties = properties;
        this.checkErrorCounter = errorCounter(meterRegistry, CHECK_OPERATION);
        this.writeErrorCounter = errorCounter(meterRegistry, WRITE_OPERATION);
    }

    public void revoke(Collection<UUID> sessionIds, Duration ttl) {
        if (!properties.enabled() || sessionIds.isEmpty()) {
            return;
        }
        try {
            for (UUID sessionId : sessionIds) {
                redisTemplate.opsForValue().set(key(sessionId), REVOKED_MARKER, ttl);
            }
        } catch (DataAccessException ex) {
            writeErrorCounter.increment();
            log.warn(
                    "access_token_revocation_redis_unavailable operation={} errorType={}",
                    WRITE_OPERATION,
                    ex.getClass().getSimpleName());
        }
    }

    public boolean isRevoked(UUID sessionId) {
        if (!properties.enabled()) {
            return false;
        }
        try {
            return Boolean.TRUE.equals(redisTemplate.hasKey(key(sessionId)));
        } catch (DataAccessException ex) {
            checkErrorCounter.increment();
            log.warn(
                    "access_token_revocation_redis_unavailable operation={} errorType={}",
                    CHECK_OPERATION,
                    ex.getClass().getSimpleName());
            return false;
        }
    }

    private static String key(UUID sessionId) {
        return KEY_PREFIX + sessionId;
    }

    private static Counter errorCounter(MeterRegistry meterRegistry, String operation) {
        return Counter.builder(ERROR_METRIC)
                .description("Access token revocation operations that failed because Redis was unavailable")
                .tag(OPERATION_TAG, operation)
                .register(meterRegistry);
    }
}
