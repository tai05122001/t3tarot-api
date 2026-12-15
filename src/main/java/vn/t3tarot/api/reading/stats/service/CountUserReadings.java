package vn.t3tarot.api.reading.stats.service;

import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import vn.t3tarot.api.reading.stats.repository.StatsRepository;

@Component
@RequiredArgsConstructor
@Transactional(readOnly = true)
class CountUserReadings {

    private final StatsRepository stats;

    long execute(UUID userId) {
        return stats.countReadings(userId);
    }
}
