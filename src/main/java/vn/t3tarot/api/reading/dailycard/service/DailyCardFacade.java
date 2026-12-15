package vn.t3tarot.api.reading.dailycard.service;

import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import vn.t3tarot.api.common.idempotency.IdempotencyKey;
import vn.t3tarot.api.reading.dailycard.entity.DailyCardDraw;

@Slf4j
@Service
@RequiredArgsConstructor
public class DailyCardFacade {

    private final DrawDailyCard drawDailyCard;

    public DailyCardDraw drawToday(UUID userId, IdempotencyKey idempotencyKey) {
        DailyCardDraw draw = drawDailyCard.execute(userId, idempotencyKey);
        log.info("dailycard.draw userId={} created={}", userId, draw.isCreated());
        return draw;
    }
}
