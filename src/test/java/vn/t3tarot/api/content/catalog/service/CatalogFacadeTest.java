package vn.t3tarot.api.content.catalog.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import vn.t3tarot.api.ApiIntegrationTest;
import vn.t3tarot.api.content.ActiveContentView;
import vn.t3tarot.api.content.CardOrientation;
import vn.t3tarot.api.content.CardView;
import vn.t3tarot.api.content.ContentApi;
import vn.t3tarot.api.content.MeaningTopic;

class CatalogFacadeTest extends ApiIntegrationTest {

    @Autowired
    private ContentApi contentApi;

    private int contentVersionId;

    @BeforeEach
    void provideContent() {
        contentVersionId = ensureActiveContent();
    }

    @Nested
    class FindActiveContent {

        @Test
        void returnsTheActiveDeckAndContentVersion() {
            assertThat(contentApi.findActiveContent()).contains(new ActiveContentView("rws", contentVersionId));
        }

        @Test
        void returnsNothingWhenNoContentVersionIsActive() {
            setFixtureContentVersionStatus("RETIRED");
            try {
                assertThat(contentApi.findActiveContent()).isEmpty();
            } finally {
                setFixtureContentVersionStatus("ACTIVE");
            }
        }
    }

    @Nested
    class HasPublishedMeaning {

        @Test
        void isTrueForPublishedMeaningOfEitherOrientation() {
            assertThat(contentApi.hasPublishedMeaning(contentVersionId, 0, CardOrientation.UPRIGHT, MeaningTopic.GENERAL))
                    .isTrue();
            assertThat(contentApi.hasPublishedMeaning(contentVersionId, 77, CardOrientation.REVERSED, MeaningTopic.GENERAL))
                    .isTrue();
        }

        @Test
        void isFalseForDraftMeaning() {
            setFixtureMeaningStatus("REVERSED", "DRAFT");
            try {
                assertThat(contentApi.hasPublishedMeaning(
                                contentVersionId, 10, CardOrientation.REVERSED, MeaningTopic.GENERAL))
                        .isFalse();
                assertThat(contentApi.hasPublishedMeaning(
                                contentVersionId, 10, CardOrientation.UPRIGHT, MeaningTopic.GENERAL))
                        .isTrue();
            } finally {
                setFixtureMeaningStatus("REVERSED", "PUBLISHED");
            }
        }

        @Test
        void isFalseForAnotherTopicAnotherVersionOrUnknownCard() {
            assertThat(contentApi.hasPublishedMeaning(contentVersionId, 0, CardOrientation.UPRIGHT, MeaningTopic.LOVE))
                    .isFalse();
            assertThat(contentApi.hasPublishedMeaning(
                            contentVersionId + 1_000, 0, CardOrientation.UPRIGHT, MeaningTopic.GENERAL))
                    .isFalse();
            assertThat(contentApi.hasPublishedMeaning(contentVersionId, 78, CardOrientation.UPRIGHT, MeaningTopic.GENERAL))
                    .isFalse();
        }
    }

    @Nested
    class FindCard {

        @Test
        void returnsTheCodeOfTheCard() {
            assertThat(contentApi.findCard(0)).contains(new CardView(0, "THE_FOOL"));
            assertThat(contentApi.findCard(77)).contains(new CardView(77, "KING_OF_PENTACLES"));
        }

        @Test
        void returnsNothingForAnIdOutsideTheDeck() {
            assertThat(contentApi.findCard(78)).isEmpty();
            assertThat(contentApi.findCard(-1)).isEmpty();
        }
    }

    @Nested
    class FindCards {

        @Test
        void returnsEveryRequestedCardByItsId() {
            assertThat(contentApi.findCards(List.of(0, 16, 77)))
                    .isEqualTo(Map.of(
                            0, new CardView(0, "THE_FOOL"),
                            16, new CardView(16, contentApi.findCard(16).orElseThrow().code()),
                            77, new CardView(77, "KING_OF_PENTACLES")));
        }

        @Test
        void collapsesDuplicateIdsAndSkipsIdsOutsideTheDeck() {
            assertThat(contentApi.findCards(List.of(0, 0, 78, -1))).isEqualTo(Map.of(0, new CardView(0, "THE_FOOL")));
        }

        @Test
        void returnsNothingForNoIds() {
            assertThat(contentApi.findCards(List.of())).isEmpty();
        }
    }
}
