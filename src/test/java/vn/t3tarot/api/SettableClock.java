package vn.t3tarot.api;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.concurrent.atomic.AtomicReference;

public final class SettableClock extends Clock {

    private final AtomicReference<Instant> fixedInstant = new AtomicReference<>();

    public void freezeAt(Instant instant) {
        fixedInstant.set(instant);
    }

    public void followSystemTime() {
        fixedInstant.set(null);
    }

    @Override
    public ZoneId getZone() {
        return ZoneOffset.UTC;
    }

    @Override
    public Clock withZone(ZoneId zone) {
        return this;
    }

    @Override
    public Instant instant() {
        Instant frozen = fixedInstant.get();
        return frozen == null ? Instant.now() : frozen;
    }
}
