package vn.t3tarot.api.credit.wallet.entity;

import java.time.Instant;
import java.time.LocalDate;

public record SettlementRules(
        LocalDate today, Instant now, String zoneId, int cycleDays, long grantTokens, int maxInactiveDays) {
}
