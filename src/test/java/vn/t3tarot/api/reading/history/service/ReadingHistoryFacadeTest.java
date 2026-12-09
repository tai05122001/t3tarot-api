package vn.t3tarot.api.reading.history.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import vn.t3tarot.api.common.constant.CommonErrorCode;
import vn.t3tarot.api.common.error.ApiException;
import vn.t3tarot.api.common.web.PageQuery;
import vn.t3tarot.api.common.web.PageResponse;
import vn.t3tarot.api.reading.history.dto.response.ReadingDetailResponse;
import vn.t3tarot.api.reading.history.dto.response.ReadingSummaryResponse;

class ReadingHistoryFacadeTest {

    private static final UUID USER_A = UUID.fromString("3f2a9c1e-7b4d-4e8a-9c2f-1a2b3c4d5e6f");
    private static final UUID READING_OF_USER_A = UUID.fromString("0192f3a4-7b2c-7d10-9a3e-5c1d2e3f4a5b");

    private final ListReadingHistory listReadingHistory = mock(ListReadingHistory.class);
    private final ViewReading viewReading = mock(ViewReading.class);
    private final ReadingHistoryFacade facade = new ReadingHistoryFacade(listReadingHistory, viewReading);

    @Test
    void returnsThePageTheUseCaseBuilt() {
        PageQuery query = new PageQuery(1, 10);
        PageResponse<ReadingSummaryResponse> page = PageResponse.of(List.of(), query, 0);
        when(listReadingHistory.execute(USER_A, query)).thenReturn(page);

        assertThat(facade.list(USER_A, query)).isSameAs(page);
    }

    @Test
    void returnsTheReadingTheUseCaseFound() {
        ReadingDetailResponse detail = mock(ReadingDetailResponse.class);
        when(viewReading.execute(USER_A, READING_OF_USER_A)).thenReturn(detail);

        assertThat(facade.view(USER_A, READING_OF_USER_A)).isSameAs(detail);
    }

    @Test
    void letsBusinessErrorsReachTheCaller() {
        when(viewReading.execute(USER_A, READING_OF_USER_A)).thenThrow(new ApiException(CommonErrorCode.NOT_FOUND));
        when(listReadingHistory.execute(USER_A, PageQuery.firstPage()))
                .thenThrow(new ApiException(CommonErrorCode.FORBIDDEN));

        assertThatThrownBy(() -> facade.view(USER_A, READING_OF_USER_A)).isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> facade.list(USER_A, PageQuery.firstPage())).isInstanceOf(ApiException.class);
    }
}
