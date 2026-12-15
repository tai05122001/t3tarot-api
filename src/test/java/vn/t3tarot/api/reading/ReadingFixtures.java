package vn.t3tarot.api.reading;

import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;

public final class ReadingFixtures {

    private static final Map<String, List<String>> POSITIONS = Map.of(
            "ONE_CARD", List.of("DAILY"),
            "THREE_CARD", List.of("PAST", "PRESENT", "FUTURE"),
            "FIVE_CARD", List.of("PAST", "PRESENT", "NEAR_FUTURE", "ADVICE", "OUTCOME"));

    private final JdbcClient jdbcClient;
    private final int contentVersionId;

    public ReadingFixtures(JdbcClient jdbcClient, int contentVersionId) {
        this.jdbcClient = jdbcClient;
        this.contentVersionId = contentVersionId;
    }

    public UUID daily(
            UUID userId, LocalDate drawDate, Instant createdAt, Instant questionExpiresAt, int cardId, boolean isReversed) {
        UUID readingId = UUID.randomUUID();
        jdbcClient.sql("""
                        INSERT INTO reading (id, user_id, kind, spread_type, topic, draw_date, status, reversal_mode,
                                             deck_id, content_version_id, idempotency_key, question_expires_at,
                                             created_at, drawn_at, updated_at)
                        VALUES (:id, :userId, 'DAILY', 'ONE_CARD', 'GENERAL', :drawDate, 'DRAWN', 'BLOCKED',
                                'rws', :contentVersionId, :key, :expiresAt, :createdAt, :createdAt, :createdAt)
                        """)
                .param("id", readingId)
                .param("userId", userId)
                .param("drawDate", drawDate)
                .param("contentVersionId", contentVersionId)
                .param("key", UUID.randomUUID())
                .param("expiresAt", utc(questionExpiresAt))
                .param("createdAt", utc(createdAt))
                .update();
        insertCards(readingId, "ONE_CARD", List.of(cardId), isReversed, createdAt);
        return readingId;
    }

    public UUID spread(
            UUID userId,
            Instant createdAt,
            Instant questionExpiresAt,
            String spreadType,
            String topic,
            String timeFrame,
            String status,
            List<Integer> cardIds) {
        UUID readingId = UUID.randomUUID();
        jdbcClient.sql("""
                        INSERT INTO reading (id, user_id, kind, spread_type, topic, time_frame, status, reversal_mode,
                                             deck_id, content_version_id, idempotency_key, quota_week_start,
                                             question_expires_at, created_at, drawn_at, updated_at)
                        VALUES (:id, :userId, 'SPREAD', :spreadType, :topic, :timeFrame, :status, 'BLOCKED',
                                'rws', :contentVersionId, :key, DATE '2026-11-16',
                                :expiresAt, :createdAt, :createdAt, :createdAt)
                        """)
                .param("id", readingId)
                .param("userId", userId)
                .param("spreadType", spreadType)
                .param("topic", topic)
                .param("timeFrame", timeFrame)
                .param("status", status)
                .param("contentVersionId", contentVersionId)
                .param("key", UUID.randomUUID())
                .param("expiresAt", utc(questionExpiresAt))
                .param("createdAt", utc(createdAt))
                .update();
        insertCards(readingId, spreadType, cardIds, true, createdAt);
        return readingId;
    }

    public UUID spreadWithoutCards(UUID userId, Instant createdAt, Instant questionExpiresAt) {
        UUID readingId = UUID.randomUUID();
        jdbcClient.sql("""
                        INSERT INTO reading (id, user_id, kind, spread_type, topic, time_frame, status, reversal_mode,
                                             deck_id, content_version_id, idempotency_key, quota_week_start,
                                             question_expires_at, created_at, updated_at)
                        VALUES (:id, :userId, 'SPREAD', 'THREE_CARD', 'LOVE', 'ONE_MONTH', 'CREATED', 'BLOCKED',
                                'rws', :contentVersionId, :key, DATE '2026-11-16',
                                :expiresAt, :createdAt, :createdAt)
                        """)
                .param("id", readingId)
                .param("userId", userId)
                .param("contentVersionId", contentVersionId)
                .param("key", UUID.randomUUID())
                .param("expiresAt", utc(questionExpiresAt))
                .param("createdAt", utc(createdAt))
                .update();
        return readingId;
    }

    public void content(UUID readingId, String question, String cardTextsJson, String overview, String adviceJson) {
        jdbcClient.sql("""
                        INSERT INTO reading_content (reading_id, question_text, card_texts, overview, advice)
                        VALUES (:readingId, :question, CAST(:cardTexts AS jsonb), :overview, CAST(:advice AS jsonb))
                        """)
                .param("readingId", readingId)
                .param("question", question)
                .param("cardTexts", cardTextsJson)
                .param("overview", overview)
                .param("advice", adviceJson)
                .update();
    }

    public void markPurged(UUID readingId, Instant purgedAt) {
        jdbcClient.sql("UPDATE reading SET content_purged_at = :purgedAt WHERE id = :readingId")
                .param("purgedAt", utc(purgedAt))
                .param("readingId", readingId)
                .update();
    }

    private void insertCards(UUID readingId, String spreadType, List<Integer> cardIds, boolean isReversed, Instant drawnAt) {
        List<String> positions = POSITIONS.get(spreadType);
        for (int index = 0; index < cardIds.size(); index++) {
            jdbcClient.sql("""
                            INSERT INTO reading_card (reading_id, position_index, position, card_id, is_reversed,
                                                      deck_id, drawn_at)
                            VALUES (:readingId, :index, :position, :cardId, :isReversed, 'rws', :drawnAt)
                            """)
                    .param("readingId", readingId)
                    .param("index", index)
                    .param("position", positions.get(index))
                    .param("cardId", cardIds.get(index))
                    .param("isReversed", isReversed && index % 2 == 0)
                    .param("drawnAt", utc(drawnAt))
                    .update();
        }
    }

    private static OffsetDateTime utc(Instant instant) {
        return OffsetDateTime.ofInstant(instant, ZoneOffset.UTC);
    }
}
