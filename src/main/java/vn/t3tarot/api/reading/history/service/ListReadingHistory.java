package vn.t3tarot.api.reading.history.service;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import vn.t3tarot.api.common.constant.CommonErrorCode;
import vn.t3tarot.api.common.error.ApiException;
import vn.t3tarot.api.common.time.VietnamClock;
import vn.t3tarot.api.common.web.PageQuery;
import vn.t3tarot.api.common.web.PageResponse;
import vn.t3tarot.api.reading.history.dto.response.ReadingCardResponse;
import vn.t3tarot.api.reading.history.dto.response.ReadingSummaryResponse;
import vn.t3tarot.api.reading.history.entity.ReadingSummary;
import vn.t3tarot.api.reading.history.repository.ReadingHistoryRepository;

@Component
@RequiredArgsConstructor
@Transactional(readOnly = true)
class ListReadingHistory {

    private final VietnamClock clock;
    private final ReadingHistoryRepository readings;
    private final ReadingCardResolver cardResolver;

    PageResponse<ReadingSummaryResponse> execute(UUID userId, PageQuery pageQuery) {
        if (!readings.isActiveUser(userId)) {
            throw new ApiException(CommonErrorCode.FORBIDDEN);
        }
        Instant now = clock.instant();
        long totalItems = readings.countByUser(userId);
        List<ReadingSummary> page = readings.findPage(userId, now, pageQuery.size(), pageQuery.offset());
        Map<UUID, List<ReadingCardResponse>> cardsByReading =
                cardResolver.resolve(userId, page.stream().map(ReadingSummary::readingId).toList());
        List<ReadingSummaryResponse> items = page.stream()
                .map(summary -> ReadingSummaryResponse.from(
                        summary, cardsByReading.getOrDefault(summary.readingId(), List.of())))
                .toList();
        return PageResponse.of(items, pageQuery, totalItems);
    }
}
