package vn.t3tarot.api.content.kbadmin.repository;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import vn.t3tarot.api.content.CardOrientation;
import vn.t3tarot.api.content.MeaningTopic;
import vn.t3tarot.api.content.kbadmin.entity.MeaningDetail;
import vn.t3tarot.api.content.kbadmin.entity.MeaningFilter;
import vn.t3tarot.api.content.kbadmin.entity.MeaningSummary;
import vn.t3tarot.api.content.kbadmin.entity.MissingSegment;
import vn.t3tarot.api.content.kbadmin.enumeration.MeaningStatus;

@Repository
@RequiredArgsConstructor
public class KbMeaningRepository {

    private static final String SUMMARY_COLUMNS = """
            cm.id, cm.card_id, c.code AS card_code, cm.orientation, cm.topic, cm.status, cm.drafted_by,
            cm.reviewed_by, cm.reviewed_at, cm.published_at, cm.updated_at
            """;

    private static final String FROM_MEANING = """
            FROM card_meaning cm JOIN card c ON c.id = cm.card_id
            """;

    private static final String COUNT_CARDS = "SELECT count(*) FROM card";

    private static final String COUNT_VALID_PUBLISHED = """
            SELECT count(*) FROM card_meaning
            WHERE content_version_id = :versionId AND status = 'PUBLISHED'
              AND published_at IS NOT NULL AND reviewed_by IS NOT NULL AND reviewed_at IS NOT NULL
              AND topic IN (:topics)
            """;

    private static final String SELECT_MISSING = """
            SELECT c.id AS card_id, o.orientation, t.topic, cm.status
            FROM card c
            CROSS JOIN (VALUES ('UPRIGHT'), ('REVERSED')) AS o (orientation)
            CROSS JOIN (VALUES %s) AS t (topic)
            LEFT JOIN card_meaning cm
                   ON cm.content_version_id = :versionId AND cm.card_id = c.id
                  AND cm.orientation = o.orientation AND cm.topic = t.topic
            WHERE cm.status IS DISTINCT FROM 'PUBLISHED' OR cm.published_at IS NULL
               OR cm.reviewed_by IS NULL OR cm.reviewed_at IS NULL
            ORDER BY c.id, o.orientation, t.topic
            """;

    private final JdbcClient jdbcClient;

    public long count(int versionId, MeaningFilter filter) {
        Map<String, Object> params = baseParams(versionId);
        String sql = "SELECT count(*) FROM card_meaning WHERE content_version_id = :versionId"
                + MeaningFilterSql.conditions(filter, params);
        return jdbcClient.sql(sql).params(params).query(Long.class).single();
    }

    public List<MeaningSummary> findPage(int versionId, MeaningFilter filter, int limit, long offset) {
        Map<String, Object> params = baseParams(versionId);
        String sql = "SELECT " + SUMMARY_COLUMNS + FROM_MEANING + " WHERE content_version_id = :versionId"
                + MeaningFilterSql.conditions(filter, params)
                + " ORDER BY card_id, orientation, topic LIMIT :limit OFFSET :offset";
        params.put("limit", limit);
        params.put("offset", offset);
        return jdbcClient.sql(sql).params(params).query((rs, rowNum) -> toSummary(rs)).list();
    }

    public Optional<MeaningDetail> find(int versionId, long meaningId) {
        String sql = "SELECT " + SUMMARY_COLUMNS
                + ", cm.keywords, cm.body, CAST(cm.senses AS text) AS senses, cm.review_note "
                + FROM_MEANING + " WHERE cm.content_version_id = :versionId AND cm.id = :meaningId";
        return jdbcClient.sql(sql)
                .param("versionId", versionId)
                .param("meaningId", meaningId)
                .query((rs, rowNum) -> new MeaningDetail(
                        toSummary(rs),
                        keywordsOf(rs),
                        rs.getString("body"),
                        rs.getString("senses"),
                        rs.getString("review_note")))
                .optional();
    }

    public int countCards() {
        return jdbcClient.sql(COUNT_CARDS).query(Integer.class).single();
    }

    public int countValidPublished(int versionId, Collection<MeaningTopic> topics) {
        return jdbcClient.sql(COUNT_VALID_PUBLISHED)
                .param("versionId", versionId)
                .param("topics", topics.stream().map(MeaningTopic::name).toList())
                .query(Integer.class)
                .single();
    }

    public List<MissingSegment> findMissing(int versionId, List<MeaningTopic> topics) {
        Map<String, Object> params = baseParams(versionId);
        List<String> values = new ArrayList<>();
        for (int index = 0; index < topics.size(); index++) {
            values.add("(:topic" + index + ")");
            params.put("topic" + index, topics.get(index).name());
        }
        String sql = SELECT_MISSING.formatted(String.join(", ", values));
        return jdbcClient.sql(sql).params(params).query((rs, rowNum) -> toMissing(rs)).list();
    }

    private static Map<String, Object> baseParams(int versionId) {
        Map<String, Object> params = new HashMap<>();
        params.put("versionId", versionId);
        return params;
    }

    private static MeaningSummary toSummary(ResultSet rs) throws SQLException {
        OffsetDateTime reviewedAt = rs.getObject("reviewed_at", OffsetDateTime.class);
        OffsetDateTime publishedAt = rs.getObject("published_at", OffsetDateTime.class);
        return new MeaningSummary(
                rs.getLong("id"),
                rs.getInt("card_id"),
                rs.getString("card_code"),
                CardOrientation.valueOf(rs.getString("orientation")),
                MeaningTopic.valueOf(rs.getString("topic")),
                MeaningStatus.valueOf(rs.getString("status")),
                rs.getString("drafted_by"),
                rs.getString("reviewed_by"),
                reviewedAt == null ? null : reviewedAt.toInstant(),
                publishedAt == null ? null : publishedAt.toInstant(),
                rs.getObject("updated_at", OffsetDateTime.class).toInstant());
    }

    private static List<String> keywordsOf(ResultSet rs) throws SQLException {
        return List.of((String[]) rs.getArray("keywords").getArray());
    }

    private static MissingSegment toMissing(ResultSet rs) throws SQLException {
        String status = rs.getString("status");
        return new MissingSegment(
                rs.getInt("card_id"),
                CardOrientation.valueOf(rs.getString("orientation")),
                MeaningTopic.valueOf(rs.getString("topic")),
                status == null ? null : MeaningStatus.valueOf(status));
    }
}
