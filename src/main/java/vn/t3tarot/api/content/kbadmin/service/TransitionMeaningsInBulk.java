package vn.t3tarot.api.content.kbadmin.service;

import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import vn.t3tarot.api.common.constant.CommonErrorCode;
import vn.t3tarot.api.common.error.ApiException;
import vn.t3tarot.api.common.idempotency.IdempotencyKey;
import vn.t3tarot.api.common.time.VietnamClock;
import vn.t3tarot.api.content.kbadmin.config.KbAdminProperties;
import vn.t3tarot.api.content.kbadmin.dto.response.BulkTransitionResponse;
import vn.t3tarot.api.content.kbadmin.dto.response.SkippedMeaningResponse;
import vn.t3tarot.api.content.kbadmin.entity.BulkSelection;
import vn.t3tarot.api.content.kbadmin.entity.MeaningRef;
import vn.t3tarot.api.content.kbadmin.entity.MeaningState;
import vn.t3tarot.api.content.kbadmin.entity.TransitionStamp;
import vn.t3tarot.api.content.kbadmin.enumeration.MeaningTransition;
import vn.t3tarot.api.content.kbadmin.repository.KbMeaningHotPathRepository;
import vn.t3tarot.api.content.shared.enumeration.ContentErrorCode;

@Component
@RequiredArgsConstructor
@Transactional
class TransitionMeaningsInBulk {

    private record Run(
            int versionId,
            MeaningTransition transition,
            TransitionStamp stamp,
            UUID actorId,
            IdempotencyKey key,
            Set<Integer> reservedCardIds) {
    }

    private final VietnamClock clock;
    private final KbAdminProperties properties;
    private final ContentVersionGuard versionGuard;
    private final KbMeaningHotPathRepository hotPath;
    private final MeaningAuditTrail auditTrail;

    BulkTransitionResponse execute(
            int versionId,
            BulkSelection selection,
            MeaningTransition transition,
            String reviewNote,
            UUID actorId,
            IdempotencyKey key) {
        requireValidSelection(selection);
        versionGuard.requireEditable(versionId);
        TransitionStamp stamp =
                new TransitionStamp(actorId.toString(), clock.instant(), ReviewNotes.normalize(reviewNote));
        Set<Integer> reserved = transition.recordsReviewer() ? properties.sensitiveCardIds() : Set.of();
        Run run = new Run(versionId, transition, stamp, actorId, key, reserved);
        return selection.hasIds() ? transitionByIds(run, selection) : transitionByFilter(run, selection);
    }

    private void requireValidSelection(BulkSelection selection) {
        boolean tooMany = selection.meaningIds().size() > properties.bulkMaxSize();
        if (!selection.isExactlyOneMode() || tooMany) {
            throw new ApiException(CommonErrorCode.INVALID_PARAM);
        }
    }

    private BulkTransitionResponse transitionByIds(Run run, BulkSelection selection) {
        Set<Long> requestedIds = selection.meaningIds();
        List<MeaningRef> updated = hotPath.transitionByIds(
                run.versionId(), requestedIds, run.transition(), run.stamp(), run.reservedCardIds());
        Set<Long> updatedIds = updated.stream().map(MeaningRef::id).collect(Collectors.toSet());
        List<SkippedMeaningResponse> skipped = skippedOf(run, requestedIds, updatedIds);
        return respond(run, updated, skipped, false);
    }

    private BulkTransitionResponse transitionByFilter(Run run, BulkSelection selection) {
        List<MeaningRef> updated = hotPath.transitionByFilter(
                run.versionId(),
                selection.filter(),
                run.transition(),
                run.stamp(),
                run.reservedCardIds(),
                properties.bulkMaxSize());
        List<SkippedMeaningResponse> skipped = hotPath
                .findMatching(run.versionId(), selection.filter(), run.transition().getFromStatus(), run.reservedCardIds())
                .stream()
                .map(ref -> new SkippedMeaningResponse(
                        ref.id(), ContentErrorCode.CARD_MEANING_REQUIRES_INDIVIDUAL_REVIEW.code()))
                .toList();
        boolean hasMore = hotPath.existsMatching(
                run.versionId(), selection.filter(), run.transition().getFromStatus(), run.reservedCardIds());
        return respond(run, updated, skipped, hasMore);
    }

    private List<SkippedMeaningResponse> skippedOf(Run run, Set<Long> requestedIds, Set<Long> updatedIds) {
        if (updatedIds.size() == requestedIds.size()) {
            return List.of();
        }
        Map<Long, MeaningState> states = hotPath.findStates(run.versionId(), requestedIds).stream()
                .collect(Collectors.toMap(MeaningState::id, Function.identity()));
        return requestedIds.stream()
                .filter(id -> !updatedIds.contains(id))
                .map(id -> new SkippedMeaningResponse(id, skipCode(states.get(id), run.transition())))
                .toList();
    }

    private String skipCode(MeaningState state, MeaningTransition transition) {
        if (state == null) {
            return CommonErrorCode.NOT_FOUND.code();
        }
        boolean awaitsIndividualReview = transition.recordsReviewer()
                && state.status() == transition.getFromStatus()
                && properties.isSensitive(state.cardId());
        return awaitsIndividualReview
                ? ContentErrorCode.CARD_MEANING_REQUIRES_INDIVIDUAL_REVIEW.code()
                : ContentErrorCode.CARD_MEANING_INVALID_TRANSITION.code();
    }

    private BulkTransitionResponse respond(
            Run run, List<MeaningRef> updated, List<SkippedMeaningResponse> skipped, boolean hasMore) {
        List<MeaningRef> ordered =
                updated.stream().sorted(Comparator.comparingLong(MeaningRef::id)).toList();
        ordered.forEach(ref ->
                auditTrail.recordTransition(run.versionId(), ref, run.transition(), run.actorId(), run.key(), true));
        return new BulkTransitionResponse(
                ordered.size(), ordered.stream().map(MeaningRef::id).toList(), skipped, hasMore);
    }
}
