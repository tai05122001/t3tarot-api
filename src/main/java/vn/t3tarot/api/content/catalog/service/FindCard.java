package vn.t3tarot.api.content.catalog.service;

import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import vn.t3tarot.api.content.CardView;
import vn.t3tarot.api.content.catalog.repository.CatalogHotPathRepository;

@Component
@RequiredArgsConstructor
@Transactional(readOnly = true)
class FindCard {

    private final CatalogHotPathRepository catalog;

    Optional<CardView> execute(int cardId) {
        return catalog.findCard(cardId);
    }
}
