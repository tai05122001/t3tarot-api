package vn.t3tarot.api.content.kbadmin.repository;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import vn.t3tarot.api.content.kbadmin.entity.ContentVersionSummary;
import vn.t3tarot.api.content.kbadmin.enumeration.ContentVersionStatus;

@Repository
@RequiredArgsConstructor
public class ContentVersionRepository {

    private static final String SELECT_SUMMARY = """
            SELECT cv.id, cv.label, cv.status, cv.activated_at, cv.created_at,
                   count(cm.id) FILTER (WHERE cm.status = 'DRAFT') AS draft_count,
                   count(cm.id) FILTER (WHERE cm.status = 'REVIEWED') AS reviewed_count,
                   count(cm.id) FILTER (WHERE cm.status = 'PUBLISHED') AS published_count
            FROM content_version cv
            LEFT JOIN card_meaning cm ON cm.content_version_id = cv.id
            """;

    private static final String SELECT_RECENT = SELECT_SUMMARY + """
            GROUP BY cv.id
            ORDER BY cv.id DESC
            LIMIT :limit
            """;

    private static final String SELECT_ONE = SELECT_SUMMARY + """
            WHERE cv.id = :versionId
            GROUP BY cv.id
            """;

    private final JdbcClient jdbcClient;

    public List<ContentVersionSummary> findRecent(int limit) {
        return jdbcClient.sql(SELECT_RECENT)
                .param("limit", limit)
                .query((rs, rowNum) -> toSummary(rs))
                .list();
    }

    public Optional<ContentVersionSummary> find(int versionId) {
        return jdbcClient.sql(SELECT_ONE)
                .param("versionId", versionId)
                .query((rs, rowNum) -> toSummary(rs))
                .optional();
    }

    private static ContentVersionSummary toSummary(ResultSet rs) throws SQLException {
        OffsetDateTime activatedAt = rs.getObject("activated_at", OffsetDateTime.class);
        return new ContentVersionSummary(
                rs.getInt("id"),
                rs.getString("label"),
                ContentVersionStatus.valueOf(rs.getString("status")),
                activatedAt == null ? null : activatedAt.toInstant(),
                rs.getObject("created_at", OffsetDateTime.class).toInstant(),
                rs.getInt("draft_count"),
                rs.getInt("reviewed_count"),
                rs.getInt("published_count"));
    }
}
