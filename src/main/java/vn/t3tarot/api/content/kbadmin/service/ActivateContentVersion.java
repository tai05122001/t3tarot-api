package vn.t3tarot.api.content.kbadmin.service;

import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import vn.t3tarot.api.audit.AuditActorType;
import vn.t3tarot.api.audit.AuditApi;
import vn.t3tarot.api.audit.AuditEntry;
import vn.t3tarot.api.common.constant.CommonErrorCode;
import vn.t3tarot.api.common.error.ApiException;
import vn.t3tarot.api.common.idempotency.IdempotencyKey;
import vn.t3tarot.api.common.time.VietnamClock;
import vn.t3tarot.api.content.MeaningTopic;
import vn.t3tarot.api.content.kbadmin.dto.response.ActivationResponse;
import vn.t3tarot.api.content.kbadmin.entity.LockedVersion;
import vn.t3tarot.api.content.kbadmin.enumeration.ContentVersionStatus;
import vn.t3tarot.api.content.kbadmin.policy.KbAdminPolicy;
import vn.t3tarot.api.content.kbadmin.repository.ContentVersionHotPathRepository;
import vn.t3tarot.api.content.shared.enumeration.ContentErrorCode;

@Component
@RequiredArgsConstructor
@Transactional
class ActivateContentVersion {

    private static final String NO_PREVIOUS_ACTIVE = "none";

    private final VietnamClock clock;
    private final ContentVersionHotPathRepository versions;
    private final CoverageCalculator coverage;
    private final AuditApi auditApi;

    ActivationResponse execute(int versionId, UUID actorId, IdempotencyKey key) {
        LockedVersion version = versions.lockForUpdate(versionId)
                .orElseThrow(() -> new ApiException(CommonErrorCode.NOT_FOUND));
        if (version.status() != ContentVersionStatus.DRAFT) {
            throw new ApiException(ContentErrorCode.CONTENT_VERSION_INVALID_TRANSITION);
        }
        int required = coverage.requiredSegmentCount();
        if (!coverage.isComplete(required, coverage.validPublishedCount(versionId))) {
            throw new ApiException(ContentErrorCode.CONTENT_VERSION_INCOMPLETE);
        }
        Instant activatedAt = clock.instant();
        Optional<Integer> previousActiveId = swapActive(versionId, activatedAt);
        recordAudit(version, previousActiveId, required, actorId, key);
        return new ActivationResponse(version.id(), version.label(), activatedAt, previousActiveId.orElse(null));
    }

    private Optional<Integer> swapActive(int versionId, Instant activatedAt) {
        try {
            Optional<Integer> previousActiveId = versions.retireActive();
            if (!versions.activate(versionId, activatedAt)) {
                throw new ApiException(ContentErrorCode.CONTENT_VERSION_ACTIVATION_CONFLICT);
            }
            return previousActiveId;
        } catch (DuplicateKeyException ex) {
            throw new ApiException(
                    ContentErrorCode.CONTENT_VERSION_ACTIVATION_CONFLICT, "another version became active first", ex);
        }
    }

    private void recordAudit(
            LockedVersion version, Optional<Integer> previousActiveId, int segmentCount, UUID actorId, IdempotencyKey key) {
        String requiredTopics = coverage.requiredTopics().stream().map(MeaningTopic::name).collect(Collectors.joining(","));
        Map<String, String> details = Map.of(
                KbAdminPolicy.AUDIT_DETAIL_VERSION_ID, String.valueOf(version.id()),
                KbAdminPolicy.AUDIT_DETAIL_PREVIOUS_ACTIVE_ID,
                        previousActiveId.map(String::valueOf).orElse(NO_PREVIOUS_ACTIVE),
                KbAdminPolicy.AUDIT_DETAIL_REQUIRED_TOPICS, requiredTopics,
                KbAdminPolicy.AUDIT_DETAIL_SEGMENT_COUNT, String.valueOf(segmentCount),
                KbAdminPolicy.AUDIT_DETAIL_IDEMPOTENCY_KEY, key.toString());
        auditApi.record(new AuditEntry(
                AuditActorType.STAFF,
                actorId.toString(),
                KbAdminPolicy.AUDIT_ACTION_VERSION_ACTIVATED,
                KbAdminPolicy.AUDIT_ENTITY_CONTENT_VERSION,
                String.valueOf(version.id()),
                details));
    }
}
