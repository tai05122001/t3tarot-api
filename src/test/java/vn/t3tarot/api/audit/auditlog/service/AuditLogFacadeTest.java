package vn.t3tarot.api.audit.auditlog.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.jayway.jsonpath.DocumentContext;
import com.jayway.jsonpath.JsonPath;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataAccessException;
import vn.t3tarot.api.ApiIntegrationTest;
import vn.t3tarot.api.audit.AuditActorType;
import vn.t3tarot.api.audit.AuditApi;
import vn.t3tarot.api.audit.AuditEntry;
import vn.t3tarot.api.common.constant.ErrorResponseKeys;

class AuditLogFacadeTest extends ApiIntegrationTest {

    private static final Instant AT = Instant.parse("2026-11-21T05:00:00Z");

    @Autowired
    private AuditApi auditApi;

    @AfterEach
    void clearRequestId() {
        MDC.remove(ErrorResponseKeys.REQUEST_ID_MDC_KEY);
    }

    private DocumentContext rowOf(String entityId) {
        String json = jdbcClient.sql("SELECT to_jsonb(a) FROM audit_log a WHERE a.entity_id = ?")
                .param(entityId)
                .query(String.class)
                .single();
        return JsonPath.parse(json);
    }

    @Nested
    class WhenRecording {

        @Test
        void appendsTheEntryWithItsFieldsRequestIdAndDetails() {
            clock.freezeAt(AT);
            MDC.put(ErrorResponseKeys.REQUEST_ID_MDC_KEY, "req-123");
            String entityId = UUID.randomUUID().toString();

            auditApi.record(new AuditEntry(
                    AuditActorType.USER, "user-a", "DRAW_CREATED", "READING", entityId, Map.of("kind", "DAILY")));

            DocumentContext row = rowOf(entityId);
            assertThat(row.read("$.actor_type", String.class)).isEqualTo("USER");
            assertThat(row.read("$.actor_id", String.class)).isEqualTo("user-a");
            assertThat(row.read("$.action", String.class)).isEqualTo("DRAW_CREATED");
            assertThat(row.read("$.entity_type", String.class)).isEqualTo("READING");
            assertThat(row.read("$.request_id", String.class)).isEqualTo("req-123");
            assertThat(row.read("$.details", Map.class)).isEqualTo(Map.of("kind", "DAILY"));
            assertThat(OffsetDateTime.parse(row.read("$.occurred_at", String.class)).toInstant())
                    .isEqualTo(AT);
        }

        @Test
        void storesNullRequestIdAndActorWhenThereIsNone() {
            String entityId = UUID.randomUUID().toString();

            auditApi.record(new AuditEntry(AuditActorType.SYSTEM, null, "PURGE", "READING", entityId, Map.of()));

            DocumentContext row = rowOf(entityId);
            assertThat(row.read("$.actor_id", Object.class)).isNull();
            assertThat(row.read("$.request_id", Object.class)).isNull();
            assertThat(row.read("$.details", Map.class)).isEmpty();
        }

        @Test
        void keepsQuotesInDetailsAsDataNotAsJson() {
            String entityId = UUID.randomUUID().toString();

            auditApi.record(new AuditEntry(
                    AuditActorType.STAFF, "staff-a", "NOTE", "READING", entityId, Map.of("k", "a\"b', 1); --")));

            assertThat(rowOf(entityId).read("$.details.k", String.class)).isEqualTo("a\"b', 1); --");
        }
    }

    @Nested
    class WhenSomeoneTriesToChangeHistory {

        @Test
        void rejectsUpdate() {
            String entityId = UUID.randomUUID().toString();
            auditApi.record(new AuditEntry(AuditActorType.USER, "user-a", "A", "READING", entityId, Map.of()));

            assertThatThrownBy(() -> jdbcClient
                            .sql("UPDATE audit_log SET action = 'B' WHERE entity_id = ?")
                            .param(entityId)
                            .update())
                    .isInstanceOf(DataAccessException.class)
                    .hasMessageContaining("append-only");
        }

        @Test
        void rejectsDelete() {
            String entityId = UUID.randomUUID().toString();
            auditApi.record(new AuditEntry(AuditActorType.USER, "user-a", "A", "READING", entityId, Map.of()));

            assertThatThrownBy(() -> jdbcClient
                            .sql("DELETE FROM audit_log WHERE entity_id = ?")
                            .param(entityId)
                            .update())
                    .isInstanceOf(DataAccessException.class)
                    .hasMessageContaining("append-only");
            assertThat(scalar(Integer.class, "SELECT count(*) FROM audit_log WHERE entity_id = ?", entityId))
                    .isEqualTo(1);
        }
    }
}
