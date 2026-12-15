package vn.t3tarot.api.reading.dailycard.dto.response;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import vn.t3tarot.api.reading.dailycard.entity.DailyReading;
import vn.t3tarot.api.reading.shared.enumeration.ReadingStatus;

class DailyCardResponseTest {

    @Test
    void mapsTheReadingAndTheCardCode() {
        UUID readingId = UUID.randomUUID();
        DailyReading reading = new DailyReading(readingId, LocalDate.of(2026, 11, 21), ReadingStatus.DRAWN, 16, true);

        DailyCardResponse response = DailyCardResponse.from(reading, "THE_TOWER");

        assertThat(response.readingId()).isEqualTo(readingId);
        assertThat(response.drawDate()).isEqualTo(LocalDate.of(2026, 11, 21));
        assertThat(response.status()).isEqualTo(ReadingStatus.DRAWN);
        assertThat(response.card()).isEqualTo(new DailyCardResponse.CardResponse(16, "THE_TOWER", true));
    }
}
