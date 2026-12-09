package vn.t3tarot.api.credit.ledger.service;

import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import vn.t3tarot.api.common.web.PageQuery;
import vn.t3tarot.api.common.web.PageResponse;
import vn.t3tarot.api.credit.ledger.dto.response.LedgerEntryResponse;

@Service
@RequiredArgsConstructor
public class LedgerFacade {

    private final ListLedgerEntries listLedgerEntries;

    public PageResponse<LedgerEntryResponse> list(UUID userId, PageQuery pageQuery) {
        return listLedgerEntries.execute(userId, pageQuery);
    }
}
