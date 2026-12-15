package vn.t3tarot.api.common.security.ratelimit;

import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.LongSupplier;

final class LocalWindowCounter {

    private static final long NANOS_PER_SECOND = 1_000_000_000L;

    private final LongSupplier nanoClock;
    private final int maxKeys;
    private final ConcurrentHashMap<String, Window> windows = new ConcurrentHashMap<>();
    private final AtomicLong lastSweepNanos;

    LocalWindowCounter(LongSupplier nanoClock, int maxKeys) {
        this.nanoClock = nanoClock;
        this.maxKeys = maxKeys;
        this.lastSweepNanos = new AtomicLong(nanoClock.getAsLong() - NANOS_PER_SECOND);
    }

    RateLimitDecision consume(String key, RateLimitProperties.Limit limit) {
        long now = nanoClock.getAsLong();
        if (!windows.containsKey(key) && !hasRoom(now)) {
            return RateLimitDecision.rejected(1);
        }
        Window window = windows.compute(key, (ignored, current) -> next(current, now, limit));
        if (window.count() <= limit.maxRequests()) {
            return RateLimitDecision.allowed();
        }
        return RateLimitDecision.rejected(secondsUntil(window.expiresAtNanos(), now));
    }

    private static Window next(Window current, long now, RateLimitProperties.Limit limit) {
        if (current == null || current.isExpiredAt(now)) {
            return new Window(1, now + limit.windowSeconds() * NANOS_PER_SECOND);
        }
        return new Window(current.count() + 1, current.expiresAtNanos());
    }

    private boolean hasRoom(long now) {
        if (windows.size() < maxKeys) {
            return true;
        }
        long lastSweep = lastSweepNanos.get();
        if (now - lastSweep >= NANOS_PER_SECOND && lastSweepNanos.compareAndSet(lastSweep, now)) {
            windows.entrySet().removeIf(entry -> entry.getValue().isExpiredAt(now));
        }
        return windows.size() < maxKeys;
    }

    private static long secondsUntil(long expiresAtNanos, long now) {
        long remainingNanos = expiresAtNanos - now;
        return Math.max(1, (remainingNanos + NANOS_PER_SECOND - 1) / NANOS_PER_SECOND);
    }

    private record Window(long count, long expiresAtNanos) {

        boolean isExpiredAt(long now) {
            return now - expiresAtNanos >= 0;
        }
    }
}
