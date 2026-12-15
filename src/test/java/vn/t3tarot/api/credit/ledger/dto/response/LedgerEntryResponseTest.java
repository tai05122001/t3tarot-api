package vn.t3tarot.api.credit.ledger.dto.response;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import vn.t3tarot.api.credit.ledger.entity.LedgerEntry;
import vn.t3tarot.api.credit.shared.enumeration.LedgerEntryType;

class LedgerEntryResponseTest {

    @Test
    void copiesEveryFieldOfTheEntry() {
        UUID readingId = UUID.fromString("0192f3a4-7b2c-7d10-9a3e-5c1d2e3f4a5b");
        Instant occurredAt = Instant.parse("2026-11-21T05:00:00Z");
        LedgerEntry entry = new LedgerEntry(
                7, LedgerEntryType.DEBIT, -15, -5, -10, 35, 2, readingId, null, "2026-12-v1", occurredAt);

        LedgerEntryResponse response = LedgerEntryResponse.from(entry);

        assertThat(response)
                .isEqualTo(new LedgerEntryResponse(
                        7, LedgerEntryType.DEBIT, -15, -5, -10, 35, 2, readingId, null, "2026-12-v1", occurredAt));
    }
}
