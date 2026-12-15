package vn.t3tarot.api.credit.ledger.service;

import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import vn.t3tarot.api.common.constant.CommonErrorCode;
import vn.t3tarot.api.common.error.ApiException;
import vn.t3tarot.api.common.web.PageQuery;
import vn.t3tarot.api.common.web.PageResponse;
import vn.t3tarot.api.credit.ledger.dto.response.LedgerEntryResponse;
import vn.t3tarot.api.credit.ledger.repository.CreditLedgerRepository;

@Component
@RequiredArgsConstructor
@Transactional(readOnly = true)
class ListLedgerEntries {

    private final CreditLedgerRepository ledger;

    PageResponse<LedgerEntryResponse> execute(UUID userId, PageQuery pageQuery) {
        if (!ledger.isActiveUser(userId)) {
            throw new ApiException(CommonErrorCode.FORBIDDEN);
        }
        long totalItems = ledger.countByUser(userId);
        List<LedgerEntryResponse> items = ledger.findPage(userId, pageQuery.size(), pageQuery.offset()).stream()
                .map(LedgerEntryResponse::from)
                .toList();
        return PageResponse.of(items, pageQuery, totalItems);
    }
}
