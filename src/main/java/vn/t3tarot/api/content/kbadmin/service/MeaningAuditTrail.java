package vn.t3tarot.api.content.kbadmin.service;

import java.util.Map;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import vn.t3tarot.api.audit.AuditActorType;
import vn.t3tarot.api.audit.AuditApi;
import vn.t3tarot.api.audit.AuditEntry;
import vn.t3tarot.api.common.idempotency.IdempotencyKey;
import vn.t3tarot.api.content.kbadmin.entity.MeaningRef;
import vn.t3tarot.api.content.kbadmin.enumeration.MeaningTransition;
import vn.t3tarot.api.content.kbadmin.policy.KbAdminPolicy;

@Component
@RequiredArgsConstructor
class MeaningAuditTrail {

    private final AuditApi auditApi;

    void recordTransition(
            int versionId, MeaningRef meaning, MeaningTransition transition, UUID actorId, IdempotencyKey key, boolean bulk) {
        Map<String, String> details = Map.of(
                KbAdminPolicy.AUDIT_DETAIL_VERSION_ID, String.valueOf(versionId),
                KbAdminPolicy.AUDIT_DETAIL_CARD_ID, String.valueOf(meaning.cardId()),
                KbAdminPolicy.AUDIT_DETAIL_ORIENTATION, meaning.orientation().name(),
                KbAdminPolicy.AUDIT_DETAIL_TOPIC, meaning.topic().name(),
                KbAdminPolicy.AUDIT_DETAIL_FROM_STATUS, transition.getFromStatus().name(),
                KbAdminPolicy.AUDIT_DETAIL_TO_STATUS, transition.getToStatus().name(),
                KbAdminPolicy.AUDIT_DETAIL_BULK, String.valueOf(bulk),
                KbAdminPolicy.AUDIT_DETAIL_IDEMPOTENCY_KEY, key.toString());
        auditApi.record(new AuditEntry(
                AuditActorType.STAFF,
                actorId.toString(),
                transition.getAuditAction(),
                KbAdminPolicy.AUDIT_ENTITY_CARD_MEANING,
                String.valueOf(meaning.id()),
                details));
    }
}
