package vn.t3tarot.api.reading.history.service;

import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import vn.t3tarot.api.common.web.PageQuery;
import vn.t3tarot.api.common.web.PageResponse;
import vn.t3tarot.api.reading.history.dto.response.ReadingDetailResponse;
import vn.t3tarot.api.reading.history.dto.response.ReadingSummaryResponse;

@Service
@RequiredArgsConstructor
public class ReadingHistoryFacade {

    private final ListReadingHistory listReadingHistory;
    private final ViewReading viewReading;

    public PageResponse<ReadingSummaryResponse> list(UUID userId, PageQuery pageQuery) {
        return listReadingHistory.execute(userId, pageQuery);
    }

    public ReadingDetailResponse view(UUID userId, UUID readingId) {
        return viewReading.execute(userId, readingId);
    }
}
