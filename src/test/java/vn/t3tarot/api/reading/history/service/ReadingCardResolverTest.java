package vn.t3tarot.api.reading.history.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import vn.t3tarot.api.common.constant.CommonErrorCode;
import vn.t3tarot.api.common.error.ApiException;
import vn.t3tarot.api.content.CardView;
import vn.t3tarot.api.content.ContentApi;
import vn.t3tarot.api.reading.history.dto.response.ReadingCardResponse;
import vn.t3tarot.api.reading.history.entity.StoredReadingCard;
import vn.t3tarot.api.reading.history.enumeration.CardPosition;
import vn.t3tarot.api.reading.history.repository.ReadingHistoryRepository;

class ReadingCardResolverTest {

    private static final UUID USER_A = UUID.fromString("3f2a9c1e-7b4d-4e8a-9c2f-1a2b3c4d5e6f");
    private static final UUID FIRST_READING = UUID.fromString("0192f3a4-7b2c-7d10-9a3e-5c1d2e3f4a5b");
    private static final UUID SECOND_READING = UUID.fromString("0192f3a4-7b2c-7d10-9a3e-5c1d2e3f4a5c");

    private final ReadingHistoryRepository readings = mock(ReadingHistoryRepository.class);
    private final ContentApi contentApi = mock(ContentApi.class);
    private final ReadingCardResolver resolver = new ReadingCardResolver(readings, contentApi);

    @Test
    void groupsCardsByReadingKeepingTheOrderOfTheRows() {
        List<UUID> ids = List.of(FIRST_READING, SECOND_READING);
        when(readings.findCards(USER_A, ids)).thenReturn(List.of(
                new StoredReadingCard(FIRST_READING, CardPosition.PAST, 7, false),
                new StoredReadingCard(FIRST_READING, CardPosition.PRESENT, 3, true),
                new StoredReadingCard(SECOND_READING, CardPosition.DAILY, 7, true)));
        when(contentApi.findCards(Set.of(7, 3)))
                .thenReturn(Map.of(7, new CardView(7, "THE_CHARIOT"), 3, new CardView(3, "THE_EMPRESS")));

        Map<UUID, List<ReadingCardResponse>> cards = resolver.resolve(USER_A, ids);

        assertThat(cards.get(FIRST_READING))
                .containsExactly(
                        new ReadingCardResponse(CardPosition.PAST, 7, "THE_CHARIOT", false),
                        new ReadingCardResponse(CardPosition.PRESENT, 3, "THE_EMPRESS", true));
        assertThat(cards.get(SECOND_READING))
                .containsExactly(new ReadingCardResponse(CardPosition.DAILY, 7, "THE_CHARIOT", true));
    }

    @Test
    void looksUpTheCatalogOnceForAllCardsOfThePage() {
        List<UUID> ids = List.of(FIRST_READING, SECOND_READING);
        when(readings.findCards(USER_A, ids)).thenReturn(List.of(
                new StoredReadingCard(FIRST_READING, CardPosition.DAILY, 7, false),
                new StoredReadingCard(SECOND_READING, CardPosition.DAILY, 7, false)));
        when(contentApi.findCards(anyCollection())).thenReturn(Map.of(7, new CardView(7, "THE_CHARIOT")));

        resolver.resolve(USER_A, ids);

        verify(contentApi).findCards(Set.of(7));
    }

    @Test
    void returnsNothingWhenNoCardWasDrawn() {
        when(readings.findCards(USER_A, List.of(FIRST_READING))).thenReturn(List.of());
        when(contentApi.findCards(Set.of())).thenReturn(Map.of());

        assertThat(resolver.resolve(USER_A, List.of(FIRST_READING))).isEmpty();
    }

    @Test
    void failsWithInternalErrorWhenADrawnCardIsMissingFromTheCatalog() {
        when(readings.findCards(USER_A, List.of(FIRST_READING)))
                .thenReturn(List.of(new StoredReadingCard(FIRST_READING, CardPosition.DAILY, 7, false)));
        when(contentApi.findCards(Set.of(7))).thenReturn(Map.of());

        assertThatThrownBy(() -> resolver.resolve(USER_A, List.of(FIRST_READING)))
                .isInstanceOfSatisfying(ApiException.class, ex ->
                        assertThat(ex.getErrorCode()).isEqualTo(CommonErrorCode.INTERNAL));
    }
}
