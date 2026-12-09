package vn.t3tarot.api.content.kbadmin.repository;

import java.util.Collection;
import java.util.Map;
import vn.t3tarot.api.content.kbadmin.entity.MeaningFilter;

final class MeaningFilterSql {

    private MeaningFilterSql() {
    }

    static String conditions(MeaningFilter filter, Map<String, Object> params) {
        StringBuilder sql = new StringBuilder();
        if (filter.status() != null) {
            sql.append(" AND status = :status");
            params.put("status", filter.status().name());
        }
        if (filter.topic() != null) {
            sql.append(" AND topic = :topic");
            params.put("topic", filter.topic().name());
        }
        if (filter.orientation() != null) {
            sql.append(" AND orientation = :orientation");
            params.put("orientation", filter.orientation().name());
        }
        if (filter.cardId() != null) {
            sql.append(" AND card_id = :cardId");
            params.put("cardId", filter.cardId());
        }
        return sql.toString();
    }

    static String excluding(Collection<Integer> excludedCardIds, Map<String, Object> params) {
        if (excludedCardIds.isEmpty()) {
            return "";
        }
        params.put("excludedCardIds", excludedCardIds);
        return " AND card_id NOT IN (:excludedCardIds)";
    }
}
