package vn.t3tarot.api.credit.ledger.dto.response;

import java.time.Instant;
import java.util.UUID;
import vn.t3tarot.api.credit.ledger.entity.LedgerEntry;
import vn.t3tarot.api.credit.shared.enumeration.LedgerEntryType;

public record LedgerEntryResponse(
        long id,
        LedgerEntryType type,
        long amount,
        long freeDelta,
        long paidDelta,
        long balanceAfter,
        int cycleNo,
        UUID readingId,
        UUID followupId,
        String priceVersion,
        Instant occurredAt) {

    public static LedgerEntryResponse from(LedgerEntry entry) {
        return new LedgerEntryResponse(
                entry.id(),
                entry.type(),
                entry.amount(),
                entry.freeDelta(),
                entry.paidDelta(),
                entry.balanceAfter(),
                entry.cycleNo(),
                entry.readingId(),
                entry.followupId(),
                entry.priceVersion(),
                entry.occurredAt());
    }
}
