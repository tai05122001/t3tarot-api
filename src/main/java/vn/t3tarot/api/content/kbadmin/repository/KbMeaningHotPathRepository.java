package vn.t3tarot.api.content.kbadmin.repository;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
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
import vn.t3tarot.api.content.kbadmin.entity.MeaningFilter;
import vn.t3tarot.api.content.kbadmin.entity.MeaningRef;
import vn.t3tarot.api.content.kbadmin.entity.MeaningState;
import vn.t3tarot.api.content.kbadmin.entity.TransitionStamp;
import vn.t3tarot.api.content.kbadmin.enumeration.MeaningStatus;
import vn.t3tarot.api.content.kbadmin.enumeration.MeaningTransition;

@Repository
@RequiredArgsConstructor
public class KbMeaningHotPathRepository {

    private static final String SELECT_STATE_COLUMNS = "SELECT id, card_id, status FROM card_meaning";

    private static final String SELECT_REF_COLUMNS = "SELECT id, card_id, orientation, topic FROM card_meaning";

    private static final String RETURNING = " RETURNING id, card_id, orientation, topic";

    private static final String RETURNING_QUALIFIED = " RETURNING card_meaning.id, card_meaning.card_id,"
            + " card_meaning.orientation, card_meaning.topic";

    private final JdbcClient jdbcClient;

    public Optional<MeaningState> findState(int versionId, long meaningId) {
        return jdbcClient.sql(SELECT_STATE_COLUMNS + " WHERE content_version_id = :versionId AND id = :meaningId")
                .param("versionId", versionId)
                .param("meaningId", meaningId)
                .query((rs, rowNum) -> toState(rs))
                .optional();
    }

    public List<MeaningState> findStates(int versionId, Collection<Long> meaningIds) {
        return jdbcClient.sql(SELECT_STATE_COLUMNS + " WHERE content_version_id = :versionId AND id IN (:meaningIds)")
                .param("versionId", versionId)
                .param("meaningIds", meaningIds)
                .query((rs, rowNum) -> toState(rs))
                .list();
    }

    public List<MeaningRef> transitionByIds(
            int versionId,
            Collection<Long> meaningIds,
            MeaningTransition transition,
            TransitionStamp stamp,
            Collection<Integer> excludedCardIds) {
        Map<String, Object> params = transitionParams(versionId, transition, stamp);
        params.put("meaningIds", meaningIds);
        String sql = updateClause(transition, stamp)
                + " WHERE content_version_id = :versionId AND status = :fromStatus AND id IN (:meaningIds)"
                + MeaningFilterSql.excluding(excludedCardIds, params)
                + RETURNING;
        return jdbcClient.sql(sql).params(params).query((rs, rowNum) -> toRef(rs)).list();
    }

    public List<MeaningRef> transitionByFilter(
            int versionId,
            MeaningFilter filter,
            MeaningTransition transition,
            TransitionStamp stamp,
            Collection<Integer> excludedCardIds,
            int limit) {
        Map<String, Object> params = transitionParams(versionId, transition, stamp);
        String picked = "WITH picked AS (SELECT id FROM card_meaning"
                + " WHERE content_version_id = :versionId AND status = :fromStatus"
                + MeaningFilterSql.conditions(filter.withoutStatus(), params)
                + MeaningFilterSql.excluding(excludedCardIds, params)
                + " ORDER BY card_id, orientation, topic LIMIT :limit FOR UPDATE SKIP LOCKED) ";
        params.put("limit", limit);
        String sql = picked + updateClause(transition, stamp)
                + " FROM picked WHERE card_meaning.id = picked.id AND card_meaning.status = :fromStatus"
                + RETURNING_QUALIFIED;
        return jdbcClient.sql(sql).params(params).query((rs, rowNum) -> toRef(rs)).list();
    }

    public List<MeaningRef> findMatching(
            int versionId, MeaningFilter filter, MeaningStatus status, Collection<Integer> includedCardIds) {
        if (includedCardIds.isEmpty()) {
            return List.of();
        }
        Map<String, Object> params = new HashMap<>();
        params.put("versionId", versionId);
        params.put("status", status.name());
        params.put("includedCardIds", includedCardIds);
        String sql = SELECT_REF_COLUMNS
                + " WHERE content_version_id = :versionId AND status = :status AND card_id IN (:includedCardIds)"
                + MeaningFilterSql.conditions(filter.withoutStatus(), params)
                + " ORDER BY card_id, orientation, topic";
        return jdbcClient.sql(sql).params(params).query((rs, rowNum) -> toRef(rs)).list();
    }

    public boolean existsMatching(
            int versionId, MeaningFilter filter, MeaningStatus status, Collection<Integer> excludedCardIds) {
        Map<String, Object> params = new HashMap<>();
        params.put("versionId", versionId);
        params.put("status", status.name());
        String sql = "SELECT EXISTS (SELECT 1 FROM card_meaning WHERE content_version_id = :versionId"
                + " AND status = :status"
                + MeaningFilterSql.conditions(filter.withoutStatus(), params)
                + MeaningFilterSql.excluding(excludedCardIds, params)
                + ")";
        return Boolean.TRUE.equals(jdbcClient.sql(sql).params(params).query(Boolean.class).single());
    }

    private static String updateClause(MeaningTransition transition, TransitionStamp stamp) {
        StringBuilder sql = new StringBuilder("UPDATE card_meaning SET status = :toStatus, updated_at = :at");
        if (transition.recordsReviewer()) {
            sql.append(", reviewed_by = :actorId, reviewed_at = :at");
        }
        if (transition.setsPublishedAt()) {
            sql.append(", published_at = :at");
        }
        if (stamp.hasReviewNote()) {
            sql.append(", review_note = :reviewNote");
        }
        return sql.toString();
    }

    private static Map<String, Object> transitionParams(
            int versionId, MeaningTransition transition, TransitionStamp stamp) {
        Map<String, Object> params = new HashMap<>();
        params.put("versionId", versionId);
        params.put("fromStatus", transition.getFromStatus().name());
        params.put("toStatus", transition.getToStatus().name());
        params.put("at", OffsetDateTime.ofInstant(stamp.at(), ZoneOffset.UTC));
        if (transition.recordsReviewer()) {
            params.put("actorId", stamp.actorId());
        }
        if (stamp.hasReviewNote()) {
            params.put("reviewNote", stamp.reviewNote());
        }
        return params;
    }

    private static MeaningState toState(ResultSet rs) throws SQLException {
        return new MeaningState(rs.getLong("id"), rs.getInt("card_id"), MeaningStatus.valueOf(rs.getString("status")));
    }

    private static MeaningRef toRef(ResultSet rs) throws SQLException {
        return new MeaningRef(
                rs.getLong("id"),
                rs.getInt("card_id"),
                CardOrientation.valueOf(rs.getString("orientation")),
                MeaningTopic.valueOf(rs.getString("topic")));
    }
}
