package vn.t3tarot.api.reading.spread.dto.response;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import vn.t3tarot.api.content.MeaningTopic;
import vn.t3tarot.api.reading.history.dto.response.ReadingCardResponse;
import vn.t3tarot.api.reading.history.enumeration.CardPosition;
import vn.t3tarot.api.reading.history.enumeration.SpreadType;
import vn.t3tarot.api.reading.history.enumeration.TimeFrame;
import vn.t3tarot.api.reading.shared.enumeration.ReadingStatus;

class SpreadReadingResponseTest {

    @Test
    void copiesTheCardListDefensively() {
        List<ReadingCardResponse> cards = new ArrayList<>();
        cards.add(new ReadingCardResponse(CardPosition.POSITION_1, 16, "THE_TOWER", false));
        SpreadReadingResponse response = new SpreadReadingResponse(
                UUID.randomUUID(),
                ReadingStatus.DRAWN,
                SpreadType.ONE_CARD,
                MeaningTopic.GENERAL,
                TimeFrame.ONE_WEEK,
                1,
                10,
                40,
                cards);

        cards.clear();

        assertThat(response.cards()).hasSize(1);
    }
}
