package vn.t3tarot.api.content.catalog.service;

import java.util.Collection;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import vn.t3tarot.api.content.CardView;
import vn.t3tarot.api.content.catalog.repository.CatalogHotPathRepository;

@Component
@RequiredArgsConstructor
@Transactional(readOnly = true)
class FindCards {

    private final CatalogHotPathRepository catalog;

    Map<Integer, CardView> execute(Collection<Integer> cardIds) {
        return catalog.findCards(cardIds);
    }
}
