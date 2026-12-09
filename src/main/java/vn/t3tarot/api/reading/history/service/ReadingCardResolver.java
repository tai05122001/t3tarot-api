package vn.t3tarot.api.reading.history.service;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import vn.t3tarot.api.common.constant.CommonErrorCode;
import vn.t3tarot.api.common.error.ApiException;
import vn.t3tarot.api.content.CardView;
import vn.t3tarot.api.content.ContentApi;
import vn.t3tarot.api.reading.history.dto.response.ReadingCardResponse;
import vn.t3tarot.api.reading.history.entity.StoredReadingCard;
import vn.t3tarot.api.reading.history.repository.ReadingHistoryRepository;

@Component
@RequiredArgsConstructor
class ReadingCardResolver {

    private final ReadingHistoryRepository readings;
    private final ContentApi contentApi;

    Map<UUID, List<ReadingCardResponse>> resolve(UUID userId, Collection<UUID> readingIds) {
        List<StoredReadingCard> stored = readings.findCards(userId, readingIds);
        Set<Integer> cardIds = stored.stream().map(StoredReadingCard::cardId).collect(Collectors.toSet());
        Map<Integer, CardView> cards = contentApi.findCards(cardIds);
        return stored.stream()
                .collect(Collectors.groupingBy(
                        StoredReadingCard::readingId,
                        LinkedHashMap::new,
                        Collectors.mapping(card -> toResponse(card, cards), Collectors.toList())));
    }

    private static ReadingCardResponse toResponse(StoredReadingCard card, Map<Integer, CardView> cards) {
        CardView view = cards.get(card.cardId());
        if (view == null) {
            throw new ApiException(CommonErrorCode.INTERNAL, "drawn card is missing from the card catalog");
        }
        return new ReadingCardResponse(card.position(), card.cardId(), view.code(), card.isReversed());
    }
}
