package vn.t3tarot.api.identity.passwordlogin.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import vn.t3tarot.api.common.error.RateLimitedException;
import vn.t3tarot.api.identity.passwordlogin.config.PasswordLoginProperties;

class PasswordHashBulkheadTest {

    private final SimpleMeterRegistry meterRegistry = new SimpleMeterRegistry();

    private PasswordHashBulkhead bulkhead(int permits, Duration acquireTimeout) {
        PasswordLoginProperties properties = new PasswordLoginProperties(
                new PasswordLoginProperties.RateLimit(true, 10, Duration.ofSeconds(60), false, 60, Duration.ofSeconds(60)),
                new PasswordLoginProperties.Bulkhead(permits, acquireTimeout));
        return new PasswordHashBulkhead(properties, meterRegistry);
    }

    @Test
    void returnsResultOfTheAction() {
        assertThat(bulkhead(1, Duration.ofMillis(50)).run(() -> "done")).isEqualTo("done");
    }

    @Test
    void releasesPermitWhenActionThrows() {
        PasswordHashBulkhead bulkhead = bulkhead(1, Duration.ofMillis(50));

        assertThatThrownBy(() -> bulkhead.run(() -> {
                    throw new IllegalStateException("boom");
                }))
                .isInstanceOf(IllegalStateException.class);

        assertThat(bulkhead.run(() -> "after")).isEqualTo("after");
    }

    @Test
    void rejectsWithRetryAfterWhenAllPermitsStayBusy() throws Exception {
        PasswordHashBulkhead bulkhead = bulkhead(1, Duration.ofMillis(50));
        CountDownLatch holding = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        try (ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor()) {
            Future<String> busy = executor.submit(() -> bulkhead.run(() -> {
                holding.countDown();
                awaitQuietly(release);
                return "busy";
            }));
            assertThat(holding.await(5, TimeUnit.SECONDS)).isTrue();

            assertThatThrownBy(() -> bulkhead.run(() -> "never"))
                    .isInstanceOfSatisfying(RateLimitedException.class, ex -> assertThat(ex.getRetryAfterSeconds())
                            .isEqualTo(1));

            release.countDown();
            assertThat(busy.get()).isEqualTo("busy");
        }
        assertThat(meterRegistry
                        .get("login_rejected_total")
                        .tag("reason", "bulkhead_full")
                        .counter()
                        .count())
                .isEqualTo(1.0);
    }

    @Test
    void waitsForAFreePermitWithinTheTimeout() throws Exception {
        PasswordHashBulkhead bulkhead = bulkhead(1, Duration.ofSeconds(5));
        CountDownLatch holding = new CountDownLatch(1);
        try (ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor()) {
            Future<String> first = executor.submit(() -> bulkhead.run(() -> {
                holding.countDown();
                sleepQuietly(150);
                return "first";
            }));
            assertThat(holding.await(5, TimeUnit.SECONDS)).isTrue();

            assertThat(bulkhead.run(() -> "second")).isEqualTo("second");
            assertThat(first.get()).isEqualTo("first");
        }
    }

    @Test
    void rejectsAndKeepsInterruptFlagWhenInterruptedWhileWaiting() throws Exception {
        PasswordHashBulkhead bulkhead = bulkhead(1, Duration.ofSeconds(30));
        CountDownLatch holding = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        try (ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor()) {
            Future<String> busy = executor.submit(() -> bulkhead.run(() -> {
                holding.countDown();
                awaitQuietly(release);
                return "busy";
            }));
            assertThat(holding.await(5, TimeUnit.SECONDS)).isTrue();
            Thread.currentThread().interrupt();

            assertThatThrownBy(() -> bulkhead.run(() -> "never")).isInstanceOf(RateLimitedException.class);
            assertThat(Thread.interrupted()).isTrue();

            release.countDown();
            assertThat(busy.get()).isEqualTo("busy");
        }
    }

    @Test
    void neverRunsMoreActionsThanPermitsAtTheSameTime() throws Exception {
        int permits = 3;
        PasswordHashBulkhead bulkhead = bulkhead(permits, Duration.ofSeconds(10));
        AtomicInteger running = new AtomicInteger();
        AtomicInteger highestSeen = new AtomicInteger();
        CountDownLatch start = new CountDownLatch(1);
        List<Future<String>> results = new ArrayList<>();
        try (ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor()) {
            for (int index = 0; index < 30; index++) {
                results.add(executor.submit(() -> {
                    start.await();
                    return bulkhead.run(() -> {
                        highestSeen.accumulateAndGet(running.incrementAndGet(), Math::max);
                        sleepQuietly(10);
                        running.decrementAndGet();
                        return "ok";
                    });
                }));
            }
            start.countDown();
            for (Future<String> result : results) {
                assertThat(result.get()).isEqualTo("ok");
            }
        }

        assertThat(highestSeen.get()).isLessThanOrEqualTo(permits);
    }

    private static void awaitQuietly(CountDownLatch latch) {
        try {
            latch.await(10, TimeUnit.SECONDS);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
        }
    }

    private static void sleepQuietly(long millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
        }
    }
}
