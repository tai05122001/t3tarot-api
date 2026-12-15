package vn.t3tarot.api.credit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

class CreditRewardResultTest {

    @Test
    void isRewardedOnlyForTheRewardedOutcome() {
        assertThat(new CreditRewardResult(CreditRewardOutcome.REWARDED, 2, 52, false).isRewarded()).isTrue();
        assertThat(new CreditRewardResult(CreditRewardOutcome.ALREADY_CLAIMED, 0, 50, false).isRewarded()).isFalse();
        assertThat(new CreditRewardResult(CreditRewardOutcome.CAP_REACHED, 0, 50, false).isRewarded()).isFalse();
        assertThat(new CreditRewardResult(CreditRewardOutcome.IDEMPOTENCY_KEY_REUSED, 0, 50, false).isRewarded())
                .isFalse();
    }

    @Test
    void requiresAnOutcome() {
        assertThatThrownBy(() -> new CreditRewardResult(null, 0, 0, false)).isInstanceOf(NullPointerException.class);
    }
}
