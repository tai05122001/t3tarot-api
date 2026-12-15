package vn.t3tarot.api.content.catalog.repository;

import java.util.Collection;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import vn.t3tarot.api.content.ActiveContentView;
import vn.t3tarot.api.content.CardOrientation;
import vn.t3tarot.api.content.CardView;
import vn.t3tarot.api.content.MeaningTopic;

@Repository
@RequiredArgsConstructor
public class CatalogHotPathRepository {

    private static final String SELECT_ACTIVE_CONTENT = """
            SELECT d.id AS deck_id, cv.id AS content_version_id
            FROM deck d
            CROSS JOIN content_version cv
            WHERE d.status = 'ACTIVE' AND cv.status = 'ACTIVE'
            """;

    private static final String EXISTS_PUBLISHED_MEANING = """
            SELECT EXISTS (
                SELECT 1 FROM card_meaning
                WHERE content_version_id = :contentVersionId
                  AND card_id = :cardId
                  AND orientation = :orientation
                  AND topic = :topic
                  AND status = 'PUBLISHED')
            """;

    private static final String SELECT_CARD = "SELECT id, code FROM card WHERE id = :cardId";

    private static final String SELECT_CARDS = "SELECT id, code FROM card WHERE id IN (:cardIds)";

    private final JdbcClient jdbcClient;

    public Optional<ActiveContentView> findActiveContent() {
        return jdbcClient.sql(SELECT_ACTIVE_CONTENT)
                .query((rs, rowNum) -> new ActiveContentView(rs.getString("deck_id"), rs.getInt("content_version_id")))
                .optional();
    }

    public boolean hasPublishedMeaning(
            int contentVersionId, int cardId, CardOrientation orientation, MeaningTopic topic) {
        return Boolean.TRUE.equals(jdbcClient.sql(EXISTS_PUBLISHED_MEANING)
                .param("contentVersionId", contentVersionId)
                .param("cardId", cardId)
                .param("orientation", orientation.name())
                .param("topic", topic.name())
                .query(Boolean.class)
                .single());
    }

    public Optional<CardView> findCard(int cardId) {
        return jdbcClient.sql(SELECT_CARD)
                .param("cardId", cardId)
                .query((rs, rowNum) -> new CardView(rs.getInt("id"), rs.getString("code")))
                .optional();
    }

    public Map<Integer, CardView> findCards(Collection<Integer> cardIds) {
        if (cardIds.isEmpty()) {
            return Map.of();
        }
        return jdbcClient.sql(SELECT_CARDS)
                .param("cardIds", cardIds)
                .query((rs, rowNum) -> new CardView(rs.getInt("id"), rs.getString("code")))
                .list()
                .stream()
                .collect(Collectors.toUnmodifiableMap(CardView::id, Function.identity()));
    }
}
