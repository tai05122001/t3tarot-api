package vn.t3tarot.api.reading.history.service;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.core.JacksonException;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;
import vn.t3tarot.api.common.constant.CommonErrorCode;
import vn.t3tarot.api.common.error.ApiException;
import vn.t3tarot.api.common.time.VietnamClock;
import vn.t3tarot.api.reading.history.dto.response.ReadingCardResponse;
import vn.t3tarot.api.reading.history.dto.response.ReadingContentResponse;
import vn.t3tarot.api.reading.history.dto.response.ReadingContentResponse.CardTextResponse;
import vn.t3tarot.api.reading.history.dto.response.ReadingDetailResponse;
import vn.t3tarot.api.reading.history.entity.ReadingDetail;
import vn.t3tarot.api.reading.history.entity.StoredReadingContent;
import vn.t3tarot.api.reading.history.repository.ReadingHistoryRepository;

@Component
@RequiredArgsConstructor
@Transactional(readOnly = true)
class ViewReading {

    private static final TypeReference<List<CardTextResponse>> CARD_TEXTS = new TypeReference<>() { };
    private static final TypeReference<List<String>> ADVICE = new TypeReference<>() { };

    private final VietnamClock clock;
    private final JsonMapper jsonMapper;
    private final ReadingHistoryRepository readings;
    private final ReadingCardResolver cardResolver;

    ReadingDetailResponse execute(UUID userId, UUID readingId) {
        if (!readings.isActiveUser(userId)) {
            throw new ApiException(CommonErrorCode.FORBIDDEN);
        }
        Instant now = clock.instant();
        ReadingDetail detail = readings.findDetail(readingId, userId, now)
                .orElseThrow(() -> new ApiException(CommonErrorCode.NOT_FOUND));
        List<ReadingCardResponse> cards =
                cardResolver.resolve(userId, List.of(readingId)).getOrDefault(readingId, List.of());
        ReadingContentResponse content = readings.findContent(readingId, userId, now)
                .map(this::toContent)
                .orElse(null);
        return ReadingDetailResponse.from(detail, cards, content);
    }

    private ReadingContentResponse toContent(StoredReadingContent stored) {
        try {
            return new ReadingContentResponse(
                    stored.questionText(),
                    parse(stored.cardTextsJson(), CARD_TEXTS),
                    stored.overview(),
                    parse(stored.adviceJson(), ADVICE));
        } catch (JacksonException ex) {
            throw new ApiException(
                    CommonErrorCode.INTERNAL, "stored reading content is malformed: " + ex.getClass().getSimpleName());
        }
    }

    private <T> T parse(String json, TypeReference<T> type) {
        return json == null ? null : jsonMapper.readValue(json, type);
    }
}
