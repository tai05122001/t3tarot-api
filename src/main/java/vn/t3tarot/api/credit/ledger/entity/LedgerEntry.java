package vn.t3tarot.api.credit.ledger.entity;

import java.time.Instant;
import java.util.UUID;
import vn.t3tarot.api.credit.shared.enumeration.LedgerEntryType;

public record LedgerEntry(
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
}
