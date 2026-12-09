package vn.t3tarot.api.content.kbadmin.entity;

import java.time.Instant;
import vn.t3tarot.api.content.kbadmin.enumeration.ContentVersionStatus;

public record ContentVersionSummary(
        int id,
        String label,
        ContentVersionStatus status,
        Instant activatedAt,
        Instant createdAt,
        int draftCount,
        int reviewedCount,
        int publishedCount) {
}
