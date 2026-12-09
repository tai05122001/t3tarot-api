package vn.t3tarot.api.common.security.ratelimit;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;

class LocalWindowCounterTest {

    private static final long SECOND = 1_000_000_000L;
    private static final RateLimitProperties.Limit LIMIT = new RateLimitProperties.Limit(3, 60);

    private final AtomicLong nanos = new AtomicLong(5 * SECOND);
    private final LocalWindowCounter counter = new LocalWindowCounter(nanos::get, 100);

    @Test
    void allowsRequestsWithinLimit() {
        for (int i = 0; i < LIMIT.maxRequests(); i++) {
            assertThat(counter.consume("key", LIMIT).isAllowed()).isTrue();
        }
    }

    @Test
    void rejectsWithRemainingSecondsWhenLimitIsExceeded() {
        IntStream.range(0, LIMIT.maxRequests()).forEach(i -> counter.consume("key", LIMIT));
        nanos.addAndGet(10 * SECOND);

        RateLimitDecision decision = counter.consume("key", LIMIT);

        assertThat(decision.isAllowed()).isFalse();
        assertThat(decision.retryAfterSeconds()).isEqualTo(50);
    }

    @Test
    void roundsRemainingTimeUpToWholeSeconds() {
        IntStream.range(0, LIMIT.maxRequests()).forEach(i -> counter.consume("key", LIMIT));
        nanos.addAndGet(59 * SECOND + SECOND / 2);

        assertThat(counter.consume("key", LIMIT).retryAfterSeconds()).isEqualTo(1);
    }

    @Test
    void startsNewWindowAfterExpiry() {
        IntStream.range(0, LIMIT.maxRequests() + 1).forEach(i -> counter.consume("key", LIMIT));
        nanos.addAndGet(60 * SECOND);

        assertThat(counter.consume("key", LIMIT).isAllowed()).isTrue();
    }

    @Test
    void countsEachKeySeparately() {
        IntStream.range(0, LIMIT.maxRequests() + 1).forEach(i -> counter.consume("first", LIMIT));

        assertThat(counter.consume("second", LIMIT).isAllowed()).isTrue();
    }

    @Test
    void rejectsNewKeysWhileTableIsFullOfLiveWindows() {
        LocalWindowCounter small = new LocalWindowCounter(nanos::get, 2);
        small.consume("a", LIMIT);
        small.consume("b", LIMIT);

        RateLimitDecision decision = small.consume("c", LIMIT);

        assertThat(decision.isAllowed()).isFalse();
        assertThat(decision.retryAfterSeconds()).isEqualTo(1);
        assertThat(small.consume("a", LIMIT).isAllowed()).isTrue();
    }

    @Test
    void reclaimsExpiredWindowsWhenTableIsFull() {
        LocalWindowCounter small = new LocalWindowCounter(nanos::get, 2);
        small.consume("a", LIMIT);
        small.consume("b", LIMIT);
        nanos.addAndGet(61 * SECOND);

        assertThat(small.consume("c", LIMIT).isAllowed()).isTrue();
    }

    @Test
    void allowsExactlyMaxRequestsWhenCalledConcurrently() throws Exception {
        int totalRequests = 100;
        AtomicInteger allowed = new AtomicInteger();
        CountDownLatch start = new CountDownLatch(1);

        try (ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor()) {
            var futures = IntStream.range(0, totalRequests)
                    .mapToObj(i -> executor.submit(() -> {
                        start.await();
                        if (counter.consume("key", LIMIT).isAllowed()) {
                            allowed.incrementAndGet();
                        }
                        return null;
                    }))
                    .toList();
            start.countDown();
            for (Future<Object> future : futures) {
                future.get();
            }
        }

        assertThat(allowed.get()).isEqualTo(LIMIT.maxRequests());
    }
}
