package vn.t3tarot.api.identity.passwordlogin.service;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import java.time.Duration;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;
import org.springframework.stereotype.Component;
import vn.t3tarot.api.common.error.RateLimitedException;
import vn.t3tarot.api.identity.passwordlogin.config.PasswordLoginProperties;

@Component
class PasswordHashBulkhead {

    private static final long RETRY_AFTER_SECONDS = 1;

    private final Semaphore permits;
    private final Duration acquireTimeout;
    private final Counter rejected;

    PasswordHashBulkhead(PasswordLoginProperties properties, MeterRegistry meterRegistry) {
        this.permits = new Semaphore(properties.bulkhead().permits());
        this.acquireTimeout = properties.bulkhead().acquireTimeout();
        this.rejected = Counter.builder("login_rejected_total")
                .description("Password login attempts rejected before verifying the password")
                .tag("reason", "bulkhead_full")
                .register(meterRegistry);
    }

    <T> T run(Supplier<T> action) {
        acquire();
        try {
            return action.get();
        } finally {
            permits.release();
        }
    }

    private void acquire() {
        try {
            if (permits.tryAcquire(acquireTimeout.toNanos(), TimeUnit.NANOSECONDS)) {
                return;
            }
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
        }
        rejected.increment();
        throw new RateLimitedException(RETRY_AFTER_SECONDS);
    }
}
