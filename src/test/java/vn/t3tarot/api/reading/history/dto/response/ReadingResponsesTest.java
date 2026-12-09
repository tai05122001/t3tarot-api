package vn.t3tarot.api.reading.history.dto.response;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import vn.t3tarot.api.content.MeaningTopic;
import vn.t3tarot.api.reading.history.entity.ReadingDetail;
import vn.t3tarot.api.reading.history.entity.ReadingSummary;
import vn.t3tarot.api.reading.history.enumeration.CardPosition;
import vn.t3tarot.api.reading.history.enumeration.ReadingKind;
import vn.t3tarot.api.reading.history.enumeration.SpreadType;
import vn.t3tarot.api.reading.shared.enumeration.ReadingStatus;

class ReadingResponsesTest {

    private static final UUID READING_OF_USER_A = UUID.fromString("0192f3a4-7b2c-7d10-9a3e-5c1d2e3f4a5b");
    private static final Instant CREATED_AT = Instant.parse("2026-11-21T05:00:00Z");
    private static final ReadingSummary SUMMARY = new ReadingSummary(
            READING_OF_USER_A,
            ReadingKind.DAILY,
            SpreadType.ONE_CARD,
            MeaningTopic.GENERAL,
            null,
            LocalDate.of(2026, 11, 21),
            ReadingStatus.DRAWN,
            CREATED_AT,
            false);

    @Test
    void summaryCopiesTheFieldsOfTheStoredReading() {
        ReadingCardResponse card = new ReadingCardResponse(CardPosition.DAILY, 16, "THE_TOWER", true);

        ReadingSummaryResponse response = ReadingSummaryResponse.from(SUMMARY, List.of(card));

        assertThat(response.readingId()).isEqualTo(READING_OF_USER_A);
        assertThat(response.kind()).isEqualTo(ReadingKind.DAILY);
        assertThat(response.drawDate()).isEqualTo(LocalDate.of(2026, 11, 21));
        assertThat(response.createdAt()).isEqualTo(CREATED_AT);
        assertThat(response.cards()).containsExactly(card);
    }

    @Test
    void summaryDoesNotSeeLaterChangesToTheCardListItWasGiven() {
        List<ReadingCardResponse> cards = new ArrayList<>();

        ReadingSummaryResponse response = ReadingSummaryResponse.from(SUMMARY, cards);
        cards.add(new ReadingCardResponse(CardPosition.DAILY, 1, "THE_MAGICIAN", false));

        assertThat(response.cards()).isEmpty();
    }

    @Test
    void detailCarriesTheExpiryAndTheContent() {
        Instant expiresAt = CREATED_AT.plusSeconds(3600);
        ReadingContentResponse content =
                new ReadingContentResponse("question", List.of(), "overview", List.of("advice"));

        ReadingDetailResponse response =
                ReadingDetailResponse.from(new ReadingDetail(SUMMARY, expiresAt), List.of(), content);

        assertThat(response.questionExpiresAt()).isEqualTo(expiresAt);
        assertThat(response.content()).isSameAs(content);
        assertThat(response.status()).isEqualTo(ReadingStatus.DRAWN);
    }

    @Test
    void detailAllowsMissingContent() {
        ReadingDetailResponse response =
                ReadingDetailResponse.from(new ReadingDetail(SUMMARY, CREATED_AT), List.of(), null);

        assertThat(response.content()).isNull();
        assertThat(response.cards()).isEmpty();
    }

    @Test
    void contentTurnsMissingListsIntoEmptyOnes() {
        ReadingContentResponse content = new ReadingContentResponse(null, null, null, null);

        assertThat(content.cardTexts()).isEmpty();
        assertThat(content.advice()).isEmpty();
        assertThat(content.question()).isNull();
        assertThat(content.overview()).isNull();
    }
}
