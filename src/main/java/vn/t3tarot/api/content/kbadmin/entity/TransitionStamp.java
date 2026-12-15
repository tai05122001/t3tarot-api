package vn.t3tarot.api.content.kbadmin.entity;

import java.time.Instant;

public record TransitionStamp(String actorId, Instant at, String reviewNote) {

    public boolean hasReviewNote() {
        return reviewNote != null;
    }
}
