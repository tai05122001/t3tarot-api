package vn.t3tarot.api.content.catalog.repository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import vn.t3tarot.api.ApiIntegrationTest;

class CardMeaningSensesMigrationTest extends ApiIntegrationTest {

    private static final String LABEL = "senses-migration";

    private int contentVersionId;

    @BeforeEach
    void createDraftVersion() {
        jdbcClient.sql("INSERT INTO content_version (label, status) VALUES (:label, 'DRAFT')")
                .param("label", LABEL)
                .update();
        contentVersionId = scalar(Integer.class, "SELECT id FROM content_version WHERE label = ?", LABEL);
    }

    @AfterEach
    void removeDraftVersion() {
        jdbcClient.sql("DELETE FROM card_meaning WHERE content_version_id = :id")
                .param("id", contentVersionId)
                .update();
        jdbcClient.sql("DELETE FROM content_version WHERE id = :id").param("id", contentVersionId).update();
    }

    private void insertMeaning(String orientation, String sensesLiteral) {
        jdbcClient.sql("""
                        INSERT INTO card_meaning (content_version_id, card_id, orientation, topic, body, drafted_by, senses)
                        VALUES (:id, 0, :orientation, 'GENERAL', 'text', 'tester', CAST(:senses AS jsonb))
                        """)
                .param("id", contentVersionId)
                .param("orientation", orientation)
                .param("senses", sensesLiteral)
                .update();
    }

    @Test
    void sensesDefaultsToAnEmptyArrayForRowsThatDoNotSetIt() {
        jdbcClient.sql("""
                        INSERT INTO card_meaning (content_version_id, card_id, orientation, topic, body, drafted_by)
                        VALUES (:id, 0, 'UPRIGHT', 'GENERAL', 'text', 'tester')
                        """)
                .param("id", contentVersionId)
                .update();

        assertThat(scalar(String.class, "SELECT senses::text FROM card_meaning WHERE content_version_id = ?",
                        contentVersionId))
                .isEqualTo("[]");
    }

    @Test
    void acceptsAnArrayOfTypedSenses() {
        insertMeaning("UPRIGHT", "[{\"type\": \"CORE\", \"meaning\": \"m\"}]");

        assertThat(scalar(Integer.class, "SELECT jsonb_array_length(senses) FROM card_meaning WHERE content_version_id = ?",
                        contentVersionId))
                .isEqualTo(1);
    }

    @Test
    void rejectsASensesValueThatIsNotAnArray() {
        assertThatThrownBy(() -> insertMeaning("UPRIGHT", "{\"type\": \"CORE\"}"))
                .isInstanceOf(DataIntegrityViolationException.class);
        assertThatThrownBy(() -> insertMeaning("REVERSED", "\"text\""))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void rejectsANullSenses() {
        assertThatThrownBy(() -> jdbcClient.sql("""
                                INSERT INTO card_meaning (content_version_id, card_id, orientation, topic, body, drafted_by, senses)
                                VALUES (:id, 0, 'UPRIGHT', 'GENERAL', 'text', 'tester', NULL)
                                """)
                        .param("id", contentVersionId)
                        .update())
                .isInstanceOf(DataIntegrityViolationException.class);
    }
}
