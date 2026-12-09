package vn.t3tarot.api.common.error;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import vn.t3tarot.api.common.constant.CommonErrorCode;

class RateLimitedExceptionTest {

    @Test
    void usesRateLimitedErrorCode() {
        RateLimitedException ex = new RateLimitedException(30);

        assertThat(ex.getErrorCode()).isEqualTo(CommonErrorCode.RATE_LIMITED);
        assertThat(ex.getRetryAfterSeconds()).isEqualTo(30);
    }

    @Test
    void neverAdvertisesLessThanOneSecond() {
        assertThat(new RateLimitedException(0).getRetryAfterSeconds()).isEqualTo(1);
        assertThat(new RateLimitedException(-5).getRetryAfterSeconds()).isEqualTo(1);
    }
}
