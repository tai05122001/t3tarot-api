package vn.t3tarot.api.credit.wallet.service;

import java.time.Instant;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import vn.t3tarot.api.common.time.VietnamClock;
import vn.t3tarot.api.credit.shared.config.CreditProperties;
import vn.t3tarot.api.credit.wallet.entity.SettlementRules;

@Component
@RequiredArgsConstructor
class SettlementRulesFactory {

    private final VietnamClock clock;
    private final CreditProperties properties;

    SettlementRules current() {
        Instant now = clock.instant();
        return new SettlementRules(
                now.atZone(VietnamClock.ZONE).toLocalDate(),
                now,
                VietnamClock.ZONE.getId(),
                properties.cycleDays(),
                properties.grantTokens(),
                properties.maxInactiveDays());
    }
}
