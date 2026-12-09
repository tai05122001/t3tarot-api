package vn.t3tarot.api.reading.spread.service;

import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import vn.t3tarot.api.common.idempotency.IdempotencyKey;
import vn.t3tarot.api.reading.spread.dto.request.CreateSpreadReadingRequest;
import vn.t3tarot.api.reading.spread.entity.SpreadReadingResult;

@Slf4j
@Service
@RequiredArgsConstructor
public class SpreadReadingFacade {

    private final CreateSpreadReading createSpreadReading;

    public SpreadReadingResult create(UUID userId, IdempotencyKey idempotencyKey, CreateSpreadReadingRequest request) {
        SpreadReadingResult result = createSpreadReading.execute(userId, idempotencyKey, request);
        log.info(
                "spread.create userId={} readingId={} created={}",
                userId,
                result.response().readingId(),
                result.isCreated());
        return result;
    }
}
