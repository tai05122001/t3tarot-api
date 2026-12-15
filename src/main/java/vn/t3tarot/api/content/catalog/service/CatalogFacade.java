package vn.t3tarot.api.content.catalog.service;

import java.util.Collection;
import java.util.Map;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import vn.t3tarot.api.content.ActiveContentView;
import vn.t3tarot.api.content.CardOrientation;
import vn.t3tarot.api.content.CardView;
import vn.t3tarot.api.content.ContentApi;
import vn.t3tarot.api.content.MeaningTopic;

@Service
@RequiredArgsConstructor
public class CatalogFacade implements ContentApi {

    private final FindActiveContent findActiveContent;
    private final CheckPublishedMeaning checkPublishedMeaning;
    private final FindCard findCard;
    private final FindCards findCards;

    @Override
    public Optional<ActiveContentView> findActiveContent() {
        return findActiveContent.execute();
    }

    @Override
    public boolean hasPublishedMeaning(
            int contentVersionId, int cardId, CardOrientation orientation, MeaningTopic topic) {
        return checkPublishedMeaning.execute(contentVersionId, cardId, orientation, topic);
    }

    @Override
    public Optional<CardView> findCard(int cardId) {
        return findCard.execute(cardId);
    }

    @Override
    public Map<Integer, CardView> findCards(Collection<Integer> cardIds) {
        return findCards.execute(cardIds);
    }
}
