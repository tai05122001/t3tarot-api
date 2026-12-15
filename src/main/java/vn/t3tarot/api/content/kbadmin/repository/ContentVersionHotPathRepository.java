package vn.t3tarot.api.content.kbadmin.repository;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import vn.t3tarot.api.content.kbadmin.entity.LockedVersion;
import vn.t3tarot.api.content.kbadmin.enumeration.ContentVersionStatus;

@Repository
@RequiredArgsConstructor
public class ContentVersionHotPathRepository {

    private static final String SELECT_FOR_SHARE = """
            SELECT id, label, status FROM content_version WHERE id = :versionId FOR SHARE
            """;

    private static final String SELECT_FOR_UPDATE = """
            SELECT id, label, status FROM content_version WHERE id = :versionId FOR UPDATE
            """;

    private static final String RETIRE_ACTIVE = """
            UPDATE content_version SET status = 'RETIRED' WHERE status = 'ACTIVE' RETURNING id
            """;

    private static final String ACTIVATE = """
            UPDATE content_version SET status = 'ACTIVE', activated_at = :activatedAt
            WHERE id = :versionId AND status = 'DRAFT'
            """;

    private final JdbcClient jdbcClient;

    public Optional<LockedVersion> lockForShare(int versionId) {
        return select(SELECT_FOR_SHARE, versionId);
    }

    public Optional<LockedVersion> lockForUpdate(int versionId) {
        return select(SELECT_FOR_UPDATE, versionId);
    }

    public Optional<Integer> retireActive() {
        return jdbcClient.sql(RETIRE_ACTIVE).query(Integer.class).optional();
    }

    public boolean activate(int versionId, Instant activatedAt) {
        return jdbcClient.sql(ACTIVATE)
                        .param("versionId", versionId)
                        .param("activatedAt", OffsetDateTime.ofInstant(activatedAt, ZoneOffset.UTC))
                        .update()
                == 1;
    }

    private Optional<LockedVersion> select(String sql, int versionId) {
        return jdbcClient.sql(sql)
                .param("versionId", versionId)
                .query((rs, rowNum) -> new LockedVersion(
                        rs.getInt("id"), rs.getString("label"), ContentVersionStatus.valueOf(rs.getString("status"))))
                .optional();
    }
}
