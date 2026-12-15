package vn.t3tarot.api.reading.spread.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import vn.t3tarot.api.common.constant.CommonErrorCode;
import vn.t3tarot.api.common.error.ApiException;
import vn.t3tarot.api.common.idempotency.IdempotencyKey;
import vn.t3tarot.api.content.MeaningTopic;
import vn.t3tarot.api.reading.history.enumeration.SpreadType;
import vn.t3tarot.api.reading.history.enumeration.TimeFrame;
import vn.t3tarot.api.reading.shared.enumeration.ReadingStatus;
import vn.t3tarot.api.reading.spread.dto.request.CreateSpreadReadingRequest;
import vn.t3tarot.api.reading.spread.dto.response.SpreadReadingResponse;
import vn.t3tarot.api.reading.spread.entity.SpreadReadingResult;

class SpreadReadingFacadeTest {

    private static final UUID USER_A = UUID.fromString("3f2a9c1e-7b4d-4e8a-9c2f-1a2b3c4d5e6f");
    private static final IdempotencyKey KEY = new IdempotencyKey(UUID.fromString("8d3f2a64-5b1e-4c7a-9f0d-2e6b7c8d9a10"));
    private static final CreateSpreadReadingRequest REQUEST = new CreateSpreadReadingRequest(
            SpreadType.ONE_CARD, MeaningTopic.GENERAL, TimeFrame.ONE_WEEK, "Placeholder question", 1, List.of(5));

    private final CreateSpreadReading createSpreadReading = mock(CreateSpreadReading.class);
    private final SpreadReadingFacade facade = new SpreadReadingFacade(createSpreadReading);

    @Test
    void returnsWhatTheUseCaseCreated() {
        SpreadReadingResponse response = new SpreadReadingResponse(
                UUID.randomUUID(),
                ReadingStatus.DRAWN,
                SpreadType.ONE_CARD,
                MeaningTopic.GENERAL,
                TimeFrame.ONE_WEEK,
                1,
                10,
                40,
                List.of());
        SpreadReadingResult result = new SpreadReadingResult(response, true);
        when(createSpreadReading.execute(USER_A, KEY, REQUEST)).thenReturn(result);

        assertThat(facade.create(USER_A, KEY, REQUEST)).isSameAs(result);
    }

    @Test
    void letsBusinessErrorsReachTheCaller() {
        when(createSpreadReading.execute(USER_A, KEY, REQUEST)).thenThrow(new ApiException(CommonErrorCode.FORBIDDEN));

        assertThatThrownBy(() -> facade.create(USER_A, KEY, REQUEST)).isInstanceOf(ApiException.class);
    }
}
