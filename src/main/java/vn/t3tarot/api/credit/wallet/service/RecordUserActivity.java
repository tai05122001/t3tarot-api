package vn.t3tarot.api.credit.wallet.service;

import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import vn.t3tarot.api.common.time.VietnamClock;
import vn.t3tarot.api.credit.wallet.repository.UserActivityHotPathRepository;

@Component
@RequiredArgsConstructor
@Transactional
class RecordUserActivity {

    private final VietnamClock clock;
    private final UserActivityHotPathRepository activity;

    void execute(UUID userId) {
        activity.insertIfAbsent(userId, clock.today());
    }
}
