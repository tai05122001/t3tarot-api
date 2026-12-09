package vn.t3tarot.api.content.catalog.repository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import vn.t3tarot.api.ApiIntegrationTest;

class CatalogSeedMigrationTest extends ApiIntegrationTest {

    private int count(String sql, Object... params) {
        return scalar(Integer.class, sql, params);
    }

    @Nested
    class SeededCards {

        @Test
        void holdsSeventyEightCardsWithIdsZeroToSeventySeven() {
            assertThat(count("SELECT count(*) FROM card")).isEqualTo(78);
            assertThat(count("SELECT count(DISTINCT id) FROM card WHERE id BETWEEN 0 AND 77")).isEqualTo(78);
            assertThat(count("SELECT count(DISTINCT code) FROM card")).isEqualTo(78);
        }

        @Test
        void splitsIntoTwentyTwoMajorAndFourteenOfEachSuit() {
            assertThat(count("SELECT count(*) FROM card WHERE arcana = 'MAJOR' AND id BETWEEN 0 AND 21 AND suit IS NULL"))
                    .isEqualTo(22);
            for (String suit : List.of("WANDS", "CUPS", "SWORDS", "PENTACLES")) {
                assertThat(count("SELECT count(*) FROM card WHERE arcana = 'MINOR' AND suit = ? AND rank BETWEEN 1 AND 14", suit))
                        .as(suit)
                        .isEqualTo(14);
            }
        }

        @Test
        void keepsTheKnownAnchorsOfTheCatalog() {
            assertThat(scalar(String.class, "SELECT code FROM card WHERE id = 0")).isEqualTo("THE_FOOL");
            assertThat(scalar(String.class, "SELECT code FROM card WHERE id = 8")).isEqualTo("STRENGTH");
            assertThat(scalar(String.class, "SELECT code FROM card WHERE id = 11")).isEqualTo("JUSTICE");
            assertThat(scalar(String.class, "SELECT code FROM card WHERE id = 22")).isEqualTo("ACE_OF_WANDS");
            assertThat(scalar(String.class, "SELECT code FROM card WHERE id = 77")).isEqualTo("KING_OF_PENTACLES");
            assertThat(scalar(String.class, "SELECT name_vi FROM card WHERE id = 0")).isEqualTo("Chàng Khờ");
        }

        @Test
        void rejectsACardOutsideTheDeckOrWithAnInconsistentRank() {
            assertThatThrownBy(() -> jdbcClient
                            .sql("INSERT INTO card (id, code, arcana, suit, rank, name_en, name_vi) VALUES (78, 'X', 'MAJOR', NULL, 0, 'x', 'x')")
                            .update())
                    .isInstanceOf(DataIntegrityViolationException.class);
            assertThatThrownBy(() -> jdbcClient
                            .sql("INSERT INTO card (id, code, arcana, suit, rank, name_en, name_vi) VALUES (5, 'Y', 'MINOR', NULL, 3, 'y', 'y')")
                            .update())
                    .isInstanceOf(DataIntegrityViolationException.class);
        }
    }

    @Nested
    class SeededDeckAndContent {

        @Test
        void hasExactlyOneActiveDeck() {
            assertThat(count("SELECT count(*) FROM deck")).isEqualTo(1);
            assertThat(count("SELECT count(*) FROM deck WHERE status = 'ACTIVE' AND id = 'rws'")).isEqualTo(1);
        }

        @Test
        void refusesASecondActiveDeck() {
            assertThatThrownBy(() -> jdbcClient
                            .sql("INSERT INTO deck (id, display_name, status) VALUES ('other', 'Other', 'ACTIVE')")
                            .update())
                    .isInstanceOf(DataIntegrityViolationException.class);
        }

        @Test
        void seedsNoCardMeaningAndNoContentVersion() {
            assertThat(count("SELECT count(*) FROM card_meaning WHERE drafted_by <> ?", FIXTURE_AUTHOR)).isZero();
            assertThat(count("SELECT count(*) FROM content_version WHERE label <> ?", FIXTURE_LABEL)).isZero();
        }

        @Test
        void refusesAPublishedMeaningWithoutReviewer() {
            int contentVersionId = ensureActiveContent();
            assertThatThrownBy(() -> jdbcClient
                            .sql("""
                                    INSERT INTO card_meaning (content_version_id, card_id, orientation, topic, body, status, drafted_by)
                                    VALUES (?, 0, 'UPRIGHT', 'LOVE', 'text', 'PUBLISHED', 'someone')
                                    """)
                            .param(contentVersionId)
                            .update())
                    .isInstanceOf(DataIntegrityViolationException.class);
        }

        @Test
        void refusesASecondActiveContentVersion() {
            ensureActiveContent();
            assertThatThrownBy(() -> jdbcClient
                            .sql("INSERT INTO content_version (label, status) VALUES ('second-active', 'ACTIVE')")
                            .update())
                    .isInstanceOf(DataIntegrityViolationException.class);
        }
    }
}
