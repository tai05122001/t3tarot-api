package vn.t3tarot.api.credit.ledger.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import vn.t3tarot.api.common.constant.CommonErrorCode;
import vn.t3tarot.api.common.error.ApiException;
import vn.t3tarot.api.common.web.PageQuery;
import vn.t3tarot.api.common.web.PageResponse;
import vn.t3tarot.api.credit.ledger.dto.response.LedgerEntryResponse;
import vn.t3tarot.api.credit.ledger.entity.LedgerEntry;
import vn.t3tarot.api.credit.ledger.repository.CreditLedgerRepository;
import vn.t3tarot.api.credit.shared.enumeration.LedgerEntryType;

class ListLedgerEntriesTest {

    private static final UUID USER_A = UUID.fromString("3f2a9c1e-7b4d-4e8a-9c2f-1a2b3c4d5e6f");
    private static final UUID READING_OF_USER_A = UUID.fromString("0192f3a4-7b2c-7d10-9a3e-5c1d2e3f4a5b");
    private static final Instant OCCURRED_AT = Instant.parse("2026-11-21T05:00:00Z");

    private final CreditLedgerRepository ledger = mock(CreditLedgerRepository.class);
    private final ListLedgerEntries listLedgerEntries = new ListLedgerEntries(ledger);

    private static LedgerEntry debit(long id) {
        return new LedgerEntry(
                id, LedgerEntryType.DEBIT, -10, -10, 0, 40, 1, READING_OF_USER_A, null, "2026-12-v1", OCCURRED_AT);
    }

    @Test
    void returnsTheRequestedPageWithTotals() {
        PageQuery query = new PageQuery(1, 2);
        when(ledger.isActiveUser(USER_A)).thenReturn(true);
        when(ledger.countByUser(USER_A)).thenReturn(5L);
        when(ledger.findPage(USER_A, 2, 2)).thenReturn(List.of(debit(3), debit(2)));

        PageResponse<LedgerEntryResponse> page = listLedgerEntries.execute(USER_A, query);

        assertThat(page.items()).extracting(LedgerEntryResponse::id).containsExactly(3L, 2L);
        assertThat(page.page()).isEqualTo(1);
        assertThat(page.size()).isEqualTo(2);
        assertThat(page.totalItems()).isEqualTo(5);
        assertThat(page.totalPages()).isEqualTo(3);
        assertThat(page.hasNext()).isTrue();
    }

    @Test
    void returnsAnEmptyPageWhenThereIsNoEntry() {
        when(ledger.isActiveUser(USER_A)).thenReturn(true);
        when(ledger.countByUser(USER_A)).thenReturn(0L);
        when(ledger.findPage(USER_A, PageQuery.DEFAULT_SIZE, 0)).thenReturn(List.of());

        PageResponse<LedgerEntryResponse> page = listLedgerEntries.execute(USER_A, PageQuery.firstPage());

        assertThat(page.items()).isEmpty();
        assertThat(page.totalItems()).isZero();
        assertThat(page.hasNext()).isFalse();
    }

    @Test
    void answersForbiddenWithoutReadingTheLedgerWhenTheAccountIsNotActive() {
        when(ledger.isActiveUser(USER_A)).thenReturn(false);

        assertThatThrownBy(() -> listLedgerEntries.execute(USER_A, PageQuery.firstPage()))
                .isInstanceOfSatisfying(ApiException.class, ex -> assertThat(ex.getErrorCode())
                        .isEqualTo(CommonErrorCode.FORBIDDEN));
        verify(ledger, never()).countByUser(USER_A);
    }
}
