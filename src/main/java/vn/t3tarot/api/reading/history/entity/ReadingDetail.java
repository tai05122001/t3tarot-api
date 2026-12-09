package vn.t3tarot.api.reading.history.entity;

import java.time.Instant;

public record ReadingDetail(ReadingSummary summary, Instant questionExpiresAt) {
}
