package vn.t3tarot.api.content.kbimport.repository;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
@RequiredArgsConstructor
public class KbImportHotPathRepository {

    public record ContentVersionRow(int id, String status) {
    }

    private static final String SELECT_CARD_CODES = "SELECT id, code FROM card ORDER BY id";

    private static final String SELECT_CONTENT_VERSION = "SELECT id, status FROM content_version WHERE label = :label";

    private static final String INSERT_DRAFT_CONTENT_VERSION = """
            INSERT INTO content_version (label, status)
            VALUES (:label, 'DRAFT')
            ON CONFLICT (label) DO NOTHING
            """;

    private static final String COUNT_GENERAL_MEANINGS = """
            SELECT count(*) FROM card_meaning
            WHERE content_version_id = :contentVersionId AND topic = 'GENERAL'
            """;

    private static final String INSERT_DRAFT_MEANING = """
            INSERT INTO card_meaning (content_version_id, card_id, orientation, topic, keywords, body, senses,
                                      status, drafted_by)
            VALUES (:contentVersionId, :cardId, :orientation, 'GENERAL',
                    ARRAY(SELECT keyword
                          FROM jsonb_array_elements_text(CAST(:keywords AS jsonb)) WITH ORDINALITY AS k (keyword, idx)
                          ORDER BY idx),
                    :body, CAST(:senses AS jsonb), 'DRAFT', :draftedBy)
            ON CONFLICT (content_version_id, card_id, orientation, topic) DO NOTHING
            """;

    private final JdbcClient jdbcClient;

    public Map<Integer, String> findCardCodes() {
        Map<Integer, String> codes = new LinkedHashMap<>();
        jdbcClient.sql(SELECT_CARD_CODES)
                .query((rs, rowNum) -> Map.entry(rs.getInt("id"), rs.getString("code")))
                .list()
                .forEach(entry -> codes.put(entry.getKey(), entry.getValue()));
        return codes;
    }

    public Optional<ContentVersionRow> findContentVersion(String label) {
        return jdbcClient.sql(SELECT_CONTENT_VERSION)
                .param("label", label)
                .query((rs, rowNum) -> new ContentVersionRow(rs.getInt("id"), rs.getString("status")))
                .optional();
    }

    public void insertDraftContentVersionIfAbsent(String label) {
        jdbcClient.sql(INSERT_DRAFT_CONTENT_VERSION).param("label", label).update();
    }

    public int countGeneralMeanings(int contentVersionId) {
        return jdbcClient.sql(COUNT_GENERAL_MEANINGS)
                .param("contentVersionId", contentVersionId)
                .query(Integer.class)
                .single();
    }

    public boolean insertDraftMeaningIfAbsent(
            int contentVersionId,
            int cardId,
            String orientation,
            String keywordsJson,
            String body,
            String sensesJson,
            String draftedBy) {
        return jdbcClient.sql(INSERT_DRAFT_MEANING)
                        .param("contentVersionId", contentVersionId)
                        .param("cardId", cardId)
                        .param("orientation", orientation)
                        .param("keywords", keywordsJson)
                        .param("body", body)
                        .param("senses", sensesJson)
                        .param("draftedBy", draftedBy)
                        .update()
                == 1;
    }
}
