package vn.t3tarot.api.reading.stats.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.UUID;
import org.junit.jupiter.api.Test;
import vn.t3tarot.api.reading.stats.repository.StatsRepository;

class CountUserReadingsTest {

    private static final UUID USER_A = UUID.fromString("3f2a9c1e-7b4d-4e8a-9c2f-1a2b3c4d5e6f");

    private final StatsRepository stats = mock(StatsRepository.class);

    @Test
    void returnsTheCountOfTheRequestedUser() {
        when(stats.countReadings(USER_A)).thenReturn(7L);

        assertThat(new CountUserReadings(stats).execute(USER_A)).isEqualTo(7);
    }
}
