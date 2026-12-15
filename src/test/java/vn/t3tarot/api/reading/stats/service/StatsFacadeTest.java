package vn.t3tarot.api.reading.stats.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.UUID;
import org.junit.jupiter.api.Test;
import vn.t3tarot.api.common.constant.CommonErrorCode;
import vn.t3tarot.api.common.error.ApiException;
import vn.t3tarot.api.reading.ReadingApi;
import vn.t3tarot.api.reading.stats.dto.response.StatsResponse;

class StatsFacadeTest {

    private static final UUID USER_A = UUID.fromString("3f2a9c1e-7b4d-4e8a-9c2f-1a2b3c4d5e6f");

    private final ViewStats viewStats = mock(ViewStats.class);
    private final CountUserReadings countUserReadings = mock(CountUserReadings.class);
    private final StatsFacade facade = new StatsFacade(viewStats, countUserReadings);

    @Test
    void returnsTheStatsTheUseCaseBuilt() {
        StatsResponse stats = mock(StatsResponse.class);
        when(viewStats.execute(USER_A)).thenReturn(stats);

        assertThat(facade.view(USER_A)).isSameAs(stats);
    }

    @Test
    void letsBusinessErrorsReachTheCaller() {
        when(viewStats.execute(USER_A)).thenThrow(new ApiException(CommonErrorCode.FORBIDDEN));

        assertThatThrownBy(() -> facade.view(USER_A)).isInstanceOf(ApiException.class);
    }

    @Test
    void servesTheReadingCountToOtherModulesThroughTheApi() {
        ReadingApi api = facade;
        when(countUserReadings.execute(USER_A)).thenReturn(12L);

        assertThat(api.countReadings(USER_A)).isEqualTo(12);
    }
}
