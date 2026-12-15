package vn.t3tarot.api.credit.ledger.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import vn.t3tarot.api.common.constant.CommonErrorCode;
import vn.t3tarot.api.common.error.ApiException;
import vn.t3tarot.api.common.web.PageQuery;
import vn.t3tarot.api.common.web.PageResponse;
import vn.t3tarot.api.credit.ledger.dto.response.LedgerEntryResponse;

class LedgerFacadeTest {

    private static final UUID USER_A = UUID.fromString("3f2a9c1e-7b4d-4e8a-9c2f-1a2b3c4d5e6f");

    private final ListLedgerEntries listLedgerEntries = mock(ListLedgerEntries.class);
    private final LedgerFacade facade = new LedgerFacade(listLedgerEntries);

    @Test
    void returnsThePageTheUseCaseBuilt() {
        PageQuery query = new PageQuery(1, 10);
        PageResponse<LedgerEntryResponse> page = PageResponse.of(List.of(), query, 0);
        when(listLedgerEntries.execute(USER_A, query)).thenReturn(page);

        assertThat(facade.list(USER_A, query)).isSameAs(page);
    }

    @Test
    void letsBusinessErrorsReachTheCaller() {
        when(listLedgerEntries.execute(USER_A, PageQuery.firstPage()))
                .thenThrow(new ApiException(CommonErrorCode.FORBIDDEN));

        assertThatThrownBy(() -> facade.list(USER_A, PageQuery.firstPage())).isInstanceOf(ApiException.class);
    }
}
