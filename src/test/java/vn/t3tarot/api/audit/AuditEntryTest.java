package vn.t3tarot.api.audit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.HashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;

class AuditEntryTest {

    private static AuditEntry entry(Map<String, String> details) {
        return new AuditEntry(AuditActorType.USER, "user-a", "DRAW_CREATED", "READING", "reading-a", details);
    }

    @Test
    void treatsMissingDetailsAsEmpty() {
        assertThat(entry(null).details()).isEmpty();
    }

    @Test
    void copiesDetailsSoLaterChangesDoNotLeakIn() {
        Map<String, String> details = new HashMap<>(Map.of("kind", "DAILY"));

        AuditEntry entry = entry(details);
        details.put("question", "must not appear");

        assertThat(entry.details()).containsOnlyKeys("kind");
        assertThatThrownBy(() -> entry.details().put("x", "y")).isInstanceOf(UnsupportedOperationException.class);
    }

    @Test
    void allowsMissingActorId() {
        AuditEntry entry = new AuditEntry(AuditActorType.SYSTEM, null, "PURGE", "READING", "reading-a", Map.of());

        assertThat(entry.actorId()).isNull();
    }

    @Test
    void requiresActorTypeActionEntityTypeAndEntityId() {
        assertThatThrownBy(() -> new AuditEntry(null, "a", "A", "T", "1", Map.of())).isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> new AuditEntry(AuditActorType.USER, "a", null, "T", "1", Map.of()))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> new AuditEntry(AuditActorType.USER, "a", "A", null, "1", Map.of()))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> new AuditEntry(AuditActorType.USER, "a", "A", "T", null, Map.of()))
                .isInstanceOf(NullPointerException.class);
    }
}
