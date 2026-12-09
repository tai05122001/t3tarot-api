package vn.t3tarot.api.content;

import java.util.Collection;
import java.util.Map;
import java.util.Optional;

public interface ContentApi {

    Optional<ActiveContentView> findActiveContent();

    boolean hasPublishedMeaning(int contentVersionId, int cardId, CardOrientation orientation, MeaningTopic topic);

    Optional<CardView> findCard(int cardId);

    Map<Integer, CardView> findCards(Collection<Integer> cardIds);
}
