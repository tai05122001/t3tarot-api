package vn.t3tarot.api.credit.wallet.service;

import static org.assertj.core.api.Assertions.assertThat;
import static vn.t3tarot.api.credit.wallet.service.WalletServiceTestSupport.DAY;
import static vn.t3tarot.api.credit.wallet.service.WalletServiceTestSupport.FIRST_MILLI_OF_NEXT_DAY;
import static vn.t3tarot.api.credit.wallet.service.WalletServiceTestSupport.LAST_MILLI_OF_DAY;
import static vn.t3tarot.api.credit.wallet.service.WalletServiceTestSupport.rulesFactoryAt;

import org.junit.jupiter.api.Test;
import vn.t3tarot.api.credit.wallet.entity.SettlementRules;

class SettlementRulesFactoryTest {

    @Test
    void usesTheLastMillisecondOfTheVietnamDayBeforeMidnight() {
        SettlementRules rules = rulesFactoryAt(LAST_MILLI_OF_DAY).current();

        assertThat(rules.today()).isEqualTo(DAY);
        assertThat(rules.now()).isEqualTo(LAST_MILLI_OF_DAY);
    }

    @Test
    void movesToTheNextVietnamDayAtMidnight() {
        SettlementRules rules = rulesFactoryAt(FIRST_MILLI_OF_NEXT_DAY).current();

        assertThat(rules.today()).isEqualTo(DAY.plusDays(1));
    }

    @Test
    void carriesTheZoneAndTheConfiguredCycleRules() {
        SettlementRules rules = rulesFactoryAt(LAST_MILLI_OF_DAY).current();

        assertThat(rules.zoneId()).isEqualTo("Asia/Ho_Chi_Minh");
        assertThat(rules.cycleDays()).isEqualTo(7);
        assertThat(rules.grantTokens()).isEqualTo(50);
        assertThat(rules.maxInactiveDays()).isEqualTo(7);
    }
}
