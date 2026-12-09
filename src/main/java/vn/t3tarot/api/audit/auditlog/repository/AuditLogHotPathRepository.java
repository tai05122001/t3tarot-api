package vn.t3tarot.api.audit.auditlog.repository;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import vn.t3tarot.api.audit.AuditActorType;

@Repository
@RequiredArgsConstructor
public class AuditLogHotPathRepository {

    private static final String INSERT = """
            INSERT INTO audit_log (occurred_at, actor_type, actor_id, action, entity_type, entity_id, request_id, details)
            VALUES (:occurredAt, :actorType, :actorId, :action, :entityType, :entityId, :requestId, CAST(:details AS jsonb))
            """;

    private final JdbcClient jdbcClient;

    public void insert(
            Instant occurredAt,
            AuditActorType actorType,
            String actorId,
            String action,
            String entityType,
            String entityId,
            String requestId,
            String detailsJson) {
        jdbcClient.sql(INSERT)
                .param("occurredAt", OffsetDateTime.ofInstant(occurredAt, ZoneOffset.UTC))
                .param("actorType", actorType.name())
                .param("actorId", actorId)
                .param("action", action)
                .param("entityType", entityType)
                .param("entityId", entityId)
                .param("requestId", requestId)
                .param("details", detailsJson)
                .update();
    }
}
