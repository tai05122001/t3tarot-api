package vn.t3tarot.api.content.catalog.service;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import vn.t3tarot.api.content.CardOrientation;
import vn.t3tarot.api.content.MeaningTopic;
import vn.t3tarot.api.content.catalog.repository.CatalogHotPathRepository;

@Component
@RequiredArgsConstructor
@Transactional(readOnly = true)
class CheckPublishedMeaning {

    private final CatalogHotPathRepository catalog;

    boolean execute(int contentVersionId, int cardId, CardOrientation orientation, MeaningTopic topic) {
        return catalog.hasPublishedMeaning(contentVersionId, cardId, orientation, topic);
    }
}
