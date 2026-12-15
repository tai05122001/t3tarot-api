package vn.t3tarot.api.content.catalog.service;

import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import vn.t3tarot.api.content.ActiveContentView;
import vn.t3tarot.api.content.catalog.repository.CatalogHotPathRepository;

@Component
@RequiredArgsConstructor
@Transactional(readOnly = true)
class FindActiveContent {

    private final CatalogHotPathRepository catalog;

    Optional<ActiveContentView> execute() {
        return catalog.findActiveContent();
    }
}
