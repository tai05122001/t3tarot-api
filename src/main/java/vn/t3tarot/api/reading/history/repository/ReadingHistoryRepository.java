package vn.t3tarot.api.reading.history.repository;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import vn.t3tarot.api.content.MeaningTopic;
import vn.t3tarot.api.reading.history.entity.ReadingDetail;
import vn.t3tarot.api.reading.history.entity.ReadingSummary;
import vn.t3tarot.api.reading.history.entity.StoredReadingCard;
import vn.t3tarot.api.reading.history.entity.StoredReadingContent;
import vn.t3tarot.api.reading.history.enumeration.CardPosition;
import vn.t3tarot.api.reading.history.enumeration.ReadingKind;
import vn.t3tarot.api.reading.history.enumeration.SpreadType;
import vn.t3tarot.api.reading.history.enumeration.TimeFrame;
import vn.t3tarot.api.reading.shared.enumeration.ReadingStatus;

@Repository
@RequiredArgsConstructor
public class ReadingHistoryRepository {

    private static final String SUMMARY_COLUMNS = """
            r.id, r.kind, r.spread_type, r.topic, r.time_frame, r.draw_date, r.status, r.created_at,
            r.question_expires_at,
            (r.content_purged_at IS NOT NULL OR r.question_expires_at <= :now) AS is_content_purged
            """;

    private static final String EXISTS_ACTIVE_USER = """
            SELECT EXISTS (SELECT 1 FROM app_user WHERE id = :userId AND status = 'ACTIVE')
            """;

    private static final String COUNT_BY_USER = "SELECT count(*) FROM reading WHERE user_id = :userId";

    private static final String SELECT_PAGE = """
            SELECT %s
            FROM reading r
            WHERE r.user_id = :userId
            ORDER BY r.created_at DESC, r.id DESC
            LIMIT :limit OFFSET :offset
            """.formatted(SUMMARY_COLUMNS);

    private static final String SELECT_DETAIL = """
            SELECT %s
            FROM reading r
            WHERE r.id = :readingId AND r.user_id = :userId
            """.formatted(SUMMARY_COLUMNS);

    private static final String SELECT_CARDS = """
            SELECT rc.reading_id, rc.position, rc.card_id, rc.is_reversed
            FROM reading_card rc
            JOIN reading r ON r.id = rc.reading_id
            WHERE r.user_id = :userId AND rc.reading_id IN (:readingIds)
            ORDER BY rc.reading_id, rc.position_index
            """;

    private static final String SELECT_CONTENT = """
            SELECT rc.question_text, rc.card_texts::text AS card_texts, rc.overview, rc.advice::text AS advice
            FROM reading_content rc
            JOIN reading r ON r.id = rc.reading_id
            WHERE rc.reading_id = :readingId AND r.user_id = :userId
              AND r.content_purged_at IS NULL AND r.question_expires_at > :now
            """;

    private final JdbcClient jdbcClient;

    public boolean isActiveUser(UUID userId) {
        return Boolean.TRUE.equals(jdbcClient.sql(EXISTS_ACTIVE_USER)
                .param("userId", userId)
                .query(Boolean.class)
                .single());
    }

    public long countByUser(UUID userId) {
        return jdbcClient.sql(COUNT_BY_USER)
                .param("userId", userId)
                .query(Long.class)
                .single();
    }

    public List<ReadingSummary> findPage(UUID userId, Instant now, int limit, long offset) {
        return jdbcClient.sql(SELECT_PAGE)
                .param("userId", userId)
                .param("now", utc(now))
                .param("limit", limit)
                .param("offset", offset)
                .query((rs, rowNum) -> toSummary(rs))
                .list();
    }

    public Optional<ReadingDetail> findDetail(UUID readingId, UUID userId, Instant now) {
        return jdbcClient.sql(SELECT_DETAIL)
                .param("readingId", readingId)
                .param("userId", userId)
                .param("now", utc(now))
                .query((rs, rowNum) -> new ReadingDetail(
                        toSummary(rs), rs.getObject("question_expires_at", OffsetDateTime.class).toInstant()))
                .optional();
    }

    public List<StoredReadingCard> findCards(UUID userId, Collection<UUID> readingIds) {
        if (readingIds.isEmpty()) {
            return List.of();
        }
        return jdbcClient.sql(SELECT_CARDS)
                .param("userId", userId)
                .param("readingIds", readingIds)
                .query((rs, rowNum) -> new StoredReadingCard(
                        rs.getObject("reading_id", UUID.class),
                        CardPosition.valueOf(rs.getString("position")),
                        rs.getInt("card_id"),
                        rs.getBoolean("is_reversed")))
                .list();
    }

    public Optional<StoredReadingContent> findContent(UUID readingId, UUID userId, Instant now) {
        return jdbcClient.sql(SELECT_CONTENT)
                .param("readingId", readingId)
                .param("userId", userId)
                .param("now", utc(now))
                .query((rs, rowNum) -> new StoredReadingContent(
                        rs.getString("question_text"),
                        rs.getString("card_texts"),
                        rs.getString("overview"),
                        rs.getString("advice")))
                .optional();
    }

    private static ReadingSummary toSummary(ResultSet rs) throws SQLException {
        String timeFrame = rs.getString("time_frame");
        return new ReadingSummary(
                rs.getObject("id", UUID.class),
                ReadingKind.valueOf(rs.getString("kind")),
                SpreadType.valueOf(rs.getString("spread_type")),
                MeaningTopic.valueOf(rs.getString("topic")),
                timeFrame == null ? null : TimeFrame.valueOf(timeFrame),
                rs.getObject("draw_date", LocalDate.class),
                ReadingStatus.valueOf(rs.getString("status")),
                rs.getObject("created_at", OffsetDateTime.class).toInstant(),
                rs.getBoolean("is_content_purged"));
    }

    private static OffsetDateTime utc(Instant instant) {
        return OffsetDateTime.ofInstant(instant, ZoneOffset.UTC);
    }
}
