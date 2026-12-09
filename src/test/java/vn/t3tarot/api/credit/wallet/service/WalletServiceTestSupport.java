package vn.t3tarot.api.credit.wallet.service;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.UUID;
import vn.t3tarot.api.common.idempotency.IdempotencyKey;
import vn.t3tarot.api.common.time.VietnamClock;
import vn.t3tarot.api.credit.CreditTestProperties;
import vn.t3tarot.api.credit.wallet.entity.SettlementRules;
import vn.t3tarot.api.credit.wallet.entity.WalletOperation;
import vn.t3tarot.api.credit.wallet.enumeration.WalletOperationStatus;

final class WalletServiceTestSupport {

    static final UUID USER_A = UUID.fromString("3f2a9c1e-7b4d-4e8a-9c2f-1a2b3c4d5e6f");
    static final UUID READING_OF_USER_A = UUID.fromString("0192f3a4-7b2c-7d10-9a3e-5c1d2e3f4a5b");
    static final IdempotencyKey KEY = new IdempotencyKey(UUID.fromString("8d3f2a64-5b1e-4c7a-9f0d-2e6b7c8d9a10"));
    static final Instant LAST_MILLI_OF_DAY = Instant.parse("2026-11-21T16:59:59.999Z");
    static final Instant FIRST_MILLI_OF_NEXT_DAY = Instant.parse("2026-11-21T17:00:00Z");
    static final LocalDate DAY = LocalDate.of(2026, 11, 21);

    private WalletServiceTestSupport() {
    }

    static VietnamClock clockAt(Instant instant) {
        return new VietnamClock(Clock.fixed(instant, ZoneOffset.UTC));
    }

    static SettlementRulesFactory rulesFactoryAt(Instant instant) {
        return new SettlementRulesFactory(clockAt(instant), CreditTestProperties.defaults());
    }

    static SettlementRules rulesAt(Instant instant) {
        return rulesFactoryAt(instant).current();
    }

    static WalletOperation operation(WalletOperationStatus status, long free, long paid) {
        return new WalletOperation(status, free, paid, 1, DAY);
    }
}
