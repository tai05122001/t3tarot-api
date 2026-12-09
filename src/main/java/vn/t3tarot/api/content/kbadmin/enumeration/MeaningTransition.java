package vn.t3tarot.api.content.kbadmin.enumeration;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

@Getter
@RequiredArgsConstructor
public enum MeaningTransition {
    APPROVE(MeaningStatus.DRAFT, MeaningStatus.REVIEWED, "KB_MEANING_REVIEWED"),
    APPROVE_AND_PUBLISH(MeaningStatus.DRAFT, MeaningStatus.PUBLISHED, "KB_MEANING_REVIEWED"),
    PUBLISH(MeaningStatus.REVIEWED, MeaningStatus.PUBLISHED, "KB_MEANING_PUBLISHED");

    private final MeaningStatus fromStatus;
    private final MeaningStatus toStatus;
    private final String auditAction;

    public boolean recordsReviewer() {
        return fromStatus == MeaningStatus.DRAFT;
    }

    public boolean setsPublishedAt() {
        return toStatus == MeaningStatus.PUBLISHED;
    }

    public static MeaningTransition approve(boolean publish) {
        return publish ? APPROVE_AND_PUBLISH : APPROVE;
    }
}
