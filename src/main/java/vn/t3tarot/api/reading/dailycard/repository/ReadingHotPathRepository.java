package vn.t3tarot.api.reading.dailycard.repository;

import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import vn.t3tarot.api.reading.dailycard.entity.DailyReading;
import vn.t3tarot.api.reading.dailycard.entity.DrawnCard;
import vn.t3tarot.api.reading.dailycard.entity.NewDailyReading;
import vn.t3tarot.api.reading.shared.enumeration.ReadingStatus;

@Repository
@RequiredArgsConstructor
public class ReadingHotPathRepository {

    private static final String INSERT_DAILY_IF_ABSENT = """
            INSERT INTO reading (id, user_id, kind, spread_type, topic, draw_date, status, reversal_mode,
                                 deck_id, content_version_id, idempotency_key, question_expires_at,
                                 created_at, drawn_at, updated_at)
            VALUES (:id, :userId, 'DAILY', 'ONE_CARD', 'GENERAL', :drawDate, 'DRAWN', :reversalMode,
                    :deckId, :contentVersionId, :idempotencyKey, :questionExpiresAt,
                    :drawnAt, :drawnAt, :drawnAt)
            ON CONFLICT DO NOTHING
            RETURNING id
            """;

    private static final String INSERT_DAILY_CARD = """
            INSERT INTO reading_card (reading_id, position_index, position, card_id, is_reversed, deck_id, drawn_at)
            VALUES (:readingId, 0, 'DAILY', :cardId, :isReversed, :deckId, :drawnAt)
            """;

    private static final String SELECT_DAILY = """
            SELECT r.id, r.draw_date, r.status, rc.card_id, rc.is_reversed
            FROM reading r
            JOIN reading_card rc ON rc.reading_id = r.id AND rc.position_index = 0
            WHERE r.user_id = :userId AND r.kind = 'DAILY' AND r.draw_date = :drawDate
            """;

    private final JdbcClient jdbcClient;

    public Optional<UUID> insertDailyIfAbsent(NewDailyReading reading) {
        return jdbcClient.sql(INSERT_DAILY_IF_ABSENT)
                .param("id", reading.id())
                .param("userId", reading.userId())
                .param("drawDate", reading.drawDate())
                .param("reversalMode", reading.reversalMode().name())
                .param("deckId", reading.deckId())
                .param("contentVersionId", reading.contentVersionId())
                .param("idempotencyKey", reading.idempotencyKey())
                .param("questionExpiresAt", utc(reading.questionExpiresAt()))
                .param("drawnAt", utc(reading.drawnAt()))
                .query(UUID.class)
                .optional();
    }

    public void insertDailyCard(UUID readingId, DrawnCard card, String deckId, Instant drawnAt) {
        jdbcClient.sql(INSERT_DAILY_CARD)
                .param("readingId", readingId)
                .param("cardId", card.cardId())
                .param("isReversed", card.isReversed())
                .param("deckId", deckId)
                .param("drawnAt", utc(drawnAt))
                .update();
    }

    public Optional<DailyReading> findDaily(UUID userId, LocalDate drawDate) {
        return jdbcClient.sql(SELECT_DAILY)
                .param("userId", userId)
                .param("drawDate", drawDate)
                .query((rs, rowNum) -> new DailyReading(
                        rs.getObject("id", UUID.class),
                        rs.getObject("draw_date", LocalDate.class),
                        ReadingStatus.valueOf(rs.getString("status")),
                        rs.getInt("card_id"),
                        rs.getBoolean("is_reversed")))
                .optional();
    }

    private static OffsetDateTime utc(Instant instant) {
        return OffsetDateTime.ofInstant(instant, ZoneOffset.UTC);
    }
}
