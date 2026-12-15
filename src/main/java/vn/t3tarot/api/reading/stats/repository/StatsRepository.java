package vn.t3tarot.api.reading.stats.repository;

import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import vn.t3tarot.api.reading.stats.entity.ReadingTotals;
import vn.t3tarot.api.reading.stats.entity.TopCard;
import vn.t3tarot.api.reading.stats.entity.TopicCount;

@Repository
@RequiredArgsConstructor
public class StatsRepository {

    private static final String SELECT_ACTIVE_MEMBER_SINCE = """
            SELECT created_at FROM app_user WHERE id = :userId AND status = 'ACTIVE'
            """;

    private static final String COUNT_READINGS = "SELECT count(*) FROM reading WHERE user_id = :userId";

    private static final String SELECT_TOTALS = """
            SELECT count(*) AS reading_count, COALESCE(SUM(followup_count), 0) AS followup_count
            FROM reading
            WHERE user_id = :userId
            """;

    private static final String COUNT_DAILY_STREAK = """
            WITH daily AS (
                SELECT draw_date, draw_date - (ROW_NUMBER() OVER (ORDER BY draw_date))::int AS island
                FROM reading
                WHERE user_id = :userId AND kind = 'DAILY' AND draw_date <= CAST(:today AS date)
            ), anchor AS (
                SELECT CASE
                           WHEN EXISTS (SELECT 1 FROM daily WHERE draw_date = CAST(:today AS date))
                               THEN CAST(:today AS date)
                           ELSE CAST(:today AS date) - 1
                       END AS draw_date
            )
            SELECT count(*)
            FROM daily
            WHERE island = (SELECT d.island FROM daily d JOIN anchor a ON a.draw_date = d.draw_date)
            """;

    private static final String COUNT_SPREADS_BY_TOPIC = """
            SELECT topic, count(*) AS topic_count
            FROM reading
            WHERE user_id = :userId AND kind = 'SPREAD'
            GROUP BY topic
            ORDER BY topic_count DESC, topic ASC
            """;

    private static final String SELECT_TOP_CARDS = """
            SELECT c.code, count(*) AS card_count
            FROM reading_card rc
            JOIN reading r ON r.id = rc.reading_id
            JOIN card c ON c.id = rc.card_id
            WHERE r.user_id = :userId
            GROUP BY c.id, c.code
            ORDER BY card_count DESC, c.id ASC
            LIMIT :limit
            """;

    private final JdbcClient jdbcClient;

    public Optional<Instant> findActiveMemberSince(UUID userId) {
        return jdbcClient.sql(SELECT_ACTIVE_MEMBER_SINCE)
                .param("userId", userId)
                .query((rs, rowNum) -> rs.getObject("created_at", OffsetDateTime.class).toInstant())
                .optional();
    }

    public long countReadings(UUID userId) {
        return jdbcClient.sql(COUNT_READINGS)
                .param("userId", userId)
                .query(Long.class)
                .single();
    }

    public ReadingTotals findTotals(UUID userId) {
        return jdbcClient.sql(SELECT_TOTALS)
                .param("userId", userId)
                .query((rs, rowNum) -> new ReadingTotals(rs.getLong("reading_count"), rs.getLong("followup_count")))
                .single();
    }

    public int countDailyStreak(UUID userId, LocalDate today) {
        return jdbcClient.sql(COUNT_DAILY_STREAK)
                .param("userId", userId)
                .param("today", today)
                .query(Integer.class)
                .single();
    }

    public List<TopicCount> countSpreadsByTopic(UUID userId) {
        return jdbcClient.sql(COUNT_SPREADS_BY_TOPIC)
                .param("userId", userId)
                .query((rs, rowNum) -> new TopicCount(rs.getString("topic"), rs.getLong("topic_count")))
                .list();
    }

    public List<TopCard> findTopCards(UUID userId, int limit) {
        return jdbcClient.sql(SELECT_TOP_CARDS)
                .param("userId", userId)
                .param("limit", limit)
                .query((rs, rowNum) -> new TopCard(rs.getString("code"), rs.getLong("card_count")))
                .list();
    }
}
