package vn.t3tarot.api.credit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDate;
import org.junit.jupiter.api.Test;

class RewardCapTest {

    private static final LocalDate DAY = LocalDate.of(2026, 12, 10);

    @Test
    void noneDoesNotApply() {
        assertThat(RewardCap.none().applies()).isFalse();
        assertThat(RewardCap.none()).isSameAs(RewardCap.none());
    }

    @Test
    void ofKeepsTheDateAndTheLimit() {
        RewardCap cap = RewardCap.of(DAY, 5);

        assertThat(cap.applies()).isTrue();
        assertThat(cap.date()).isEqualTo(DAY);
        assertThat(cap.limit()).isEqualTo(5);
    }

    @Test
    void refusesAMissingDateOrALimitBelowOne() {
        assertThatThrownBy(() -> RewardCap.of(null, 5)).isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> RewardCap.of(DAY, 0)).isInstanceOf(IllegalArgumentException.class);
    }
}
