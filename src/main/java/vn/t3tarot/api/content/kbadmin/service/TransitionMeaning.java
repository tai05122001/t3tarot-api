package vn.t3tarot.api.content.kbadmin.service;

import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import vn.t3tarot.api.common.constant.CommonErrorCode;
import vn.t3tarot.api.common.error.ApiException;
import vn.t3tarot.api.common.idempotency.IdempotencyKey;
import vn.t3tarot.api.common.time.VietnamClock;
import vn.t3tarot.api.content.kbadmin.config.KbAdminProperties;
import vn.t3tarot.api.content.kbadmin.dto.response.MeaningDetailResponse;
import vn.t3tarot.api.content.kbadmin.entity.MeaningRef;
import vn.t3tarot.api.content.kbadmin.entity.MeaningState;
import vn.t3tarot.api.content.kbadmin.entity.TransitionStamp;
import vn.t3tarot.api.content.kbadmin.enumeration.MeaningTransition;
import vn.t3tarot.api.content.kbadmin.repository.KbMeaningHotPathRepository;
import vn.t3tarot.api.content.kbadmin.repository.KbMeaningRepository;
import vn.t3tarot.api.content.shared.enumeration.ContentErrorCode;

@Component
@RequiredArgsConstructor
@Transactional
class TransitionMeaning {

    private final VietnamClock clock;
    private final KbAdminProperties properties;
    private final ContentVersionGuard versionGuard;
    private final KbMeaningHotPathRepository hotPath;
    private final KbMeaningRepository reader;
    private final MeaningAuditTrail auditTrail;
    private final MeaningResponseMapper mapper;

    MeaningDetailResponse execute(
            int versionId,
            long meaningId,
            MeaningTransition transition,
            String reviewNote,
            UUID actorId,
            IdempotencyKey key) {
        versionGuard.requireEditable(versionId);
        MeaningState state = hotPath.findState(versionId, meaningId)
                .orElseThrow(() -> new ApiException(CommonErrorCode.NOT_FOUND));
        String note = ReviewNotes.normalize(reviewNote);
        if (transition.recordsReviewer() && properties.isSensitive(state.cardId()) && note == null) {
            throw new ApiException(ContentErrorCode.CARD_MEANING_REVIEW_NOTE_REQUIRED);
        }
        TransitionStamp stamp = new TransitionStamp(actorId.toString(), clock.instant(), note);
        List<MeaningRef> updated = hotPath.transitionByIds(versionId, List.of(meaningId), transition, stamp, List.of());
        if (updated.isEmpty()) {
            throw new ApiException(ContentErrorCode.CARD_MEANING_INVALID_TRANSITION);
        }
        auditTrail.recordTransition(versionId, updated.get(0), transition, actorId, key, false);
        return reader.find(versionId, meaningId)
                .map(mapper::detail)
                .orElseThrow(() -> new ApiException(CommonErrorCode.INTERNAL, "meaning is missing after update"));
    }
}
