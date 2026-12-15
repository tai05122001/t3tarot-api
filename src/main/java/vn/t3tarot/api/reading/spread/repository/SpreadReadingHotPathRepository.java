package vn.t3tarot.api.reading.spread.repository;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import vn.t3tarot.api.content.MeaningTopic;
import vn.t3tarot.api.reading.history.enumeration.CardPosition;
import vn.t3tarot.api.reading.history.enumeration.ReadingKind;
import vn.t3tarot.api.reading.history.enumeration.SpreadType;
import vn.t3tarot.api.reading.history.enumeration.TimeFrame;
import vn.t3tarot.api.reading.shared.enumeration.ReadingStatus;
import vn.t3tarot.api.reading.spread.entity.NewSpreadReading;
import vn.t3tarot.api.reading.spread.entity.SpreadCard;
import vn.t3tarot.api.reading.spread.entity.StoredSpreadCard;
import vn.t3tarot.api.reading.spread.entity.StoredSpreadReading;

@Repository
@RequiredArgsConstructor
public class SpreadReadingHotPathRepository {

    private static final String INSERT_SPREAD_IF_ABSENT = """
            INSERT INTO reading (id, user_id, kind, spread_type, topic, time_frame, status, reversal_mode,
                                 deck_id, content_version_id, idempotency_key, question_expires_at,
                                 credit_cost, price_version, question_limit, created_at, drawn_at, updated_at)
            VALUES (:id, :userId, 'SPREAD', :spreadType, :topic, :timeFrame, 'DRAWN', :reversalMode,
                    :deckId, :contentVersionId, :idempotencyKey, :questionExpiresAt,
                    :creditCost, :priceVersion, :questionLimit, :drawnAt, :drawnAt, :drawnAt)
            ON CONFLICT DO NOTHING
            RETURNING id
            """;

    private static final String INSERT_CARD = """
            INSERT INTO reading_card (reading_id, position_index, position, card_id, is_reversed, deck_id,
                                      picked_index, drawn_at)
            VALUES (:readingId, :positionIndex, :position, :cardId, :isReversed, :deckId, :pickedIndex, :drawnAt)
            """;

    private static final String INSERT_QUESTION = """
            INSERT INTO reading_content (reading_id, question_text, created_at, updated_at)
            VALUES (:readingId, :questionText, :createdAt, :createdAt)
            """;

    private static final String SELECT_BY_KEY = """
            SELECT r.id, r.kind, r.spread_type, r.topic, r.time_frame, r.status, r.question_limit, r.credit_cost,
                   r.price_version
            FROM reading r
            WHERE r.user_id = :userId AND r.idempotency_key = :idempotencyKey
            """;

    private static final String SELECT_CARDS = """
            SELECT rc.position_index, rc.position, rc.card_id, rc.is_reversed, rc.picked_index
            FROM reading_card rc
            JOIN reading r ON r.id = rc.reading_id
            WHERE r.user_id = :userId AND rc.reading_id = :readingId
            ORDER BY rc.position_index
            """;

    private final JdbcClient jdbcClient;

    public Optional<UUID> insertIfAbsent(NewSpreadReading reading) {
        return jdbcClient.sql(INSERT_SPREAD_IF_ABSENT)
                .param("id", reading.id())
                .param("userId", reading.userId())
                .param("spreadType", reading.spreadType().name())
                .param("topic", reading.topic().name())
                .param("timeFrame", reading.timeFrame().name())
                .param("reversalMode", reading.reversalMode().name())
                .param("deckId", reading.deckId())
                .param("contentVersionId", reading.contentVersionId())
                .param("idempotencyKey", reading.idempotencyKey())
                .param("questionExpiresAt", utc(reading.questionExpiresAt()))
                .param("creditCost", reading.creditCost())
                .param("priceVersion", reading.priceVersion())
                .param("questionLimit", reading.questionLimit())
                .param("drawnAt", utc(reading.drawnAt()))
                .query(UUID.class)
                .optional();
    }

    public void insertCard(UUID readingId, SpreadCard card, String deckId, Instant drawnAt) {
        jdbcClient.sql(INSERT_CARD)
                .param("readingId", readingId)
                .param("positionIndex", card.positionIndex())
                .param("position", card.position().name())
                .param("cardId", card.cardId())
                .param("isReversed", card.isReversed())
                .param("deckId", deckId)
                .param("pickedIndex", card.pickedIndex())
                .param("drawnAt", utc(drawnAt))
                .update();
    }

    public void insertQuestion(UUID readingId, String questionText, Instant createdAt) {
        jdbcClient.sql(INSERT_QUESTION)
                .param("readingId", readingId)
                .param("questionText", questionText)
                .param("createdAt", utc(createdAt))
                .update();
    }

    public Optional<StoredSpreadReading> findByKey(UUID userId, UUID idempotencyKey) {
        return jdbcClient.sql(SELECT_BY_KEY)
                .param("userId", userId)
                .param("idempotencyKey", idempotencyKey)
                .query((rs, rowNum) -> new StoredSpreadReading(
                        rs.getObject("id", UUID.class),
                        ReadingKind.valueOf(rs.getString("kind")),
                        SpreadType.valueOf(rs.getString("spread_type")),
                        MeaningTopic.valueOf(rs.getString("topic")),
                        timeFrameOf(rs.getString("time_frame")),
                        ReadingStatus.valueOf(rs.getString("status")),
                        rs.getInt("question_limit"),
                        rs.getLong("credit_cost"),
                        rs.getString("price_version"),
                        List.of()))
                .optional()
                .map(header -> withCards(userId, header));
    }

    private StoredSpreadReading withCards(UUID userId, StoredSpreadReading header) {
        List<StoredSpreadCard> cards = jdbcClient.sql(SELECT_CARDS)
                .param("userId", userId)
                .param("readingId", header.readingId())
                .query((rs, rowNum) -> new StoredSpreadCard(
                        rs.getInt("position_index"),
                        CardPosition.valueOf(rs.getString("position")),
                        rs.getInt("card_id"),
                        rs.getBoolean("is_reversed"),
                        rs.getObject("picked_index", Integer.class)))
                .list();
        return new StoredSpreadReading(
                header.readingId(),
                header.kind(),
                header.spreadType(),
                header.topic(),
                header.timeFrame(),
                header.status(),
                header.questionLimit(),
                header.creditCost(),
                header.priceVersion(),
                cards);
    }

    private static TimeFrame timeFrameOf(String value) {
        return value == null ? null : TimeFrame.valueOf(value);
    }

    private static OffsetDateTime utc(Instant instant) {
        return OffsetDateTime.ofInstant(instant, ZoneOffset.UTC);
    }
}
