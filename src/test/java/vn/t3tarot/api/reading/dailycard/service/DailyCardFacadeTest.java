package vn.t3tarot.api.reading.dailycard.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.LocalDate;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import vn.t3tarot.api.common.constant.CommonErrorCode;
import vn.t3tarot.api.common.error.ApiException;
import vn.t3tarot.api.common.idempotency.IdempotencyKey;
import vn.t3tarot.api.reading.dailycard.dto.response.DailyCardResponse;
import vn.t3tarot.api.reading.dailycard.entity.DailyCardDraw;
import vn.t3tarot.api.reading.dailycard.entity.DailyReading;
import vn.t3tarot.api.reading.shared.enumeration.ReadingStatus;

class DailyCardFacadeTest {

    private static final UUID USER_A = UUID.fromString("3f2a9c1e-7b4d-4e8a-9c2f-1a2b3c4d5e6f");
    private static final IdempotencyKey KEY = new IdempotencyKey(UUID.fromString("8d3f2a64-5b1e-4c7a-9f0d-2e6b7c8d9a10"));

    private final DrawDailyCard drawDailyCard = mock(DrawDailyCard.class);
    private final DailyCardFacade facade = new DailyCardFacade(drawDailyCard);

    @Test
    void returnsWhatTheUseCaseDrew() {
        DailyReading reading = new DailyReading(UUID.randomUUID(), LocalDate.of(2026, 11, 21), ReadingStatus.DRAWN, 16, false);
        DailyCardDraw draw = new DailyCardDraw(DailyCardResponse.from(reading, "THE_TOWER"), true);
        when(drawDailyCard.execute(USER_A, KEY)).thenReturn(draw);

        assertThat(facade.drawToday(USER_A, KEY)).isSameAs(draw);
    }

    @Test
    void letsBusinessErrorsReachTheCaller() {
        when(drawDailyCard.execute(USER_A, KEY)).thenThrow(new ApiException(CommonErrorCode.FORBIDDEN));

        assertThatThrownBy(() -> facade.drawToday(USER_A, KEY)).isInstanceOf(ApiException.class);
    }
}
