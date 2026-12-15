package vn.t3tarot.api.reading.stats.service;

import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import vn.t3tarot.api.reading.ReadingApi;
import vn.t3tarot.api.reading.stats.dto.response.StatsResponse;

@Service
@RequiredArgsConstructor
public class StatsFacade implements ReadingApi {

    private final ViewStats viewStats;
    private final CountUserReadings countUserReadings;

    public StatsResponse view(UUID userId) {
        return viewStats.execute(userId);
    }

    @Override
    public long countReadings(UUID userId) {
        return countUserReadings.execute(userId);
    }
}
