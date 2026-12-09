package vn.t3tarot.api.audit;

import java.util.Map;
import java.util.Objects;

public record AuditEntry(
        AuditActorType actorType,
        String actorId,
        String action,
        String entityType,
        String entityId,
        Map<String, String> details) {

    public AuditEntry {
        Objects.requireNonNull(actorType, "actorType");
        Objects.requireNonNull(action, "action");
        Objects.requireNonNull(entityType, "entityType");
        Objects.requireNonNull(entityId, "entityId");
        details = details == null ? Map.of() : Map.copyOf(details);
    }
}
